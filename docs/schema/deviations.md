# Schema — ERD deviations and Firebird implementation notes

The ERD (`docs/ERD-CUBS-Page-3.jpg`) is the field-level contract. The approved decision is to
**keep the schema as built** and record every difference here rather than change the database.
Each row states what the ERD says, what `V1__schema.sql` actually does, and the consequence.

Migration files `V1__schema.sql` and `V2__seed.sql` are byte-identical to the ones already
applied (`flyway_schema_history` version 2), so their checksums still validate.

## Deviations from the ERD

| # | ERD | Schema as built | Consequence |
|---|---|---|---|
| 1 | `QuotationTransfer.cash_sale_id INT` (FK → CashSale, UNIQUE) | **absent**; the link exists only in reverse, as `cash_sale.source_quotation_id` | A transfer cannot be traced to the cash sale it produced. Reporting "which transfer created this bill" requires joining through customer + date. |
| 2 | `ReportTemplateSorting(template_id, field_key, sort_direction ASC/DESC, sort_order)` | **no such table**; sorting is folded into `report_template_column.sort_order` and `report_template_setting` | Sorting is per column rather than an ordered list, and `ASC`/`DESC` has no typed home. CUBS_14 needs a decision on how direction is stored. |
| 3 | `Module(module_id, module_code, module_name, description)` | **no such table**; `module_code VARCHAR(40)` is free text in all three access tables | No referential integrity on module codes and no module list to drive the CUBS_11 matrix. Mitigated in code by the `ModuleCode` enum, which a test pins to the V2 seed. |
| 4 | `User.password_changed_at DATETIME` | **absent** | Password-age policy or expiry cannot be implemented without a migration. |
| 5 | `DocumentNumberSetting.padding_length INT` | **absent**; padding is implied by the format string | The spec constraint "running number segment shall contain at least four (4) digits" cannot be validated structurally — only by parsing the format. |
| 6 | `PaymentKnockoff.applied_amount DECIMAL(12,2)` | named `knocked_off_amount`, plus an extra `remaining_balance DECIMAL(12,2)` | Naming drift only. The extra column is a useful denormalisation for receipts. |
| 7 | `SalesDocument.remarks TEXT` | `remarks` exists on `payment` only | Quotation and cash-sale remarks cannot be recorded without a migration. |
| 8 | — | extra table `report_template_setting(template_id, setting_key, setting_value)` | Not in the ERD. Harmless key/value extension used by CUBS_14. |

Deliberate additions beyond the ERD that make the model work:

- `document_line_item.line_no` — needed for stable row ordering in a printed document.
- `company_profile.logo_data / logo_filename / logo_content_type` — the ERD only names
  `logo_file VARCHAR(255)`; the bytes have to be stored somewhere, and CUBS_10 requires upload.
- `audit_trail.old_values / new_values` — supports the old/new value note the design shows.

## ERD versus use case spec — decisions in force

These are contradictions between the two source documents, already resolved:

| Topic | ERD | Use case spec | Decision in force |
|---|---|---|---|
| Tax | `SalesDocument.tax_amount` exists | never mentioned; no tax field, no tax rule | Column kept, always `0.00`, tax row hidden. No tax feature. |
| Overpayment | `Payment.unapplied_amount` implies overpayment is allowed | E-3 forbids payment > outstanding | **Spec wins**: overpayment is rejected, `unapplied_amount` stays `0.00`. |
| Report types | `template_key` has 3 values (Quotation / CashSale / Receipt) | CUBS_14 customises 4 types (adds Sales History) | Schema already allows 4 via its `CHECK` constraint. |

## Firebird implementation notes

Two behaviours cost real debugging time at M0 and are recorded so they are not rediscovered.

### 1. Unquoted identifiers fold to UPPERCASE

Every identifier in `V1__schema.sql` is unquoted and therefore uppercase in the catalogue. The
Java mappings and every SQL statement in this codebase use the same unquoted names.

### 2. Flyway's history table is the exception — lowercase *and* quoted

Flyway creates `"flyway_schema_history"` with quoted lowercase identifiers. Its columns are
`"installed_rank"`, `"version"`, `"description"`, `"type"`, `"script"`, `"checksum"`,
`"installed_by"`, `"installed_on"`, `"execution_time"`, `"success"`.

Consequences, both of which produced "unknown name" errors before being fixed:

- The table **and** every column it uses must be quoted in SQL:
  `SELECT "version" FROM "flyway_schema_history"`.
- `"success"` is declared **`SMALLINT` holding 0/1**, not `BOOLEAN`. Comparing it to `TRUE`
  raises `conversion error from string "1"`. Either compare to `1`, or read the column and let
  the driver convert (which is what `SchemaHealthService` does).

### 3. `COUNT(*)` is BIGINT

Read it as `Long` and narrow in Java. Asking Jaybird for an `Integer` is not reliable.

## Known gap: `List of Requirements.doc` is empty

The handed-over requirements document contains only its section headings (A. Functional
Requirements, B. Non-Functional Requirements) and no requirement rows. The use case
specification is therefore the sole functional source of truth, and the traceability matrix in
`docs/traceability.md` is built from it.

## Added during M1 — two interpretation decisions

### CUBS_11 E-1 contradicts itself

The basic flow says "the system validates that every **selected** module keeps at least the
View right", while E-1 words the same failure as "when a module is left **without any right**".
Read literally, the second sentence makes it impossible to revoke a module, which is the purpose
of an access-control screen.

**Implemented:** Add, Edit or Delete can never be granted without View (you cannot change what
you cannot see), and a module with no rights at all means "no access" and is allowed.
`AccessControlServiceTest` proves both.

**Decided, 2026-12-06:** the owner instructed that the remaining open items be closed, which
confirms the implemented reading — a module left without any right is not shown, so a revoked
module disappears and its screens are unreachable. The alternative reading, where every selected
module keeps at least View and therefore cannot be revoked, is a one-line change in
`AccessControlService.validate` if this ever needs reversing.

### E-mail delivery is not configured

CUBS_01 A-1 and CUBS_07 A-2 require credentials to be sent by e-mail. No SMTP account has been
supplied, so `CredentialDelivery` has a logging implementation that records the message instead
of sending it, and the reset dialog displays the temporary password for the administrator to
pass on. Adding a real mailer later is one class plus `spring.mail.*` settings.
## V5 - the customer phone is optional

**Spec:** CUBS_02 E-1 reads "Customer name and customer phone are required", and the handover schema
enforced it with `phone VARCHAR(20) NOT NULL`.

**Change:** the owner asked for the customer name to be the only compulsory field. V5 drops the
NOT NULL constraint and `CustomerService` no longer rejects a missing phone. The format rule still
applies when a phone is supplied: eight to fifteen digits.

**Why it is recorded here:** this is a deliberate change to an accepted requirement, not a defect.
The message in `messages.properties` was changed with it so the screen and the rule agree.
## V6 - a unit price may be negative

**Spec:** CUBS_03/04 E-1 assume positive amounts, and the handover schema enforced it with
`ck_doc_line_money CHECK (unit_price >= 0 AND total_price >= 0)`, plus matching checks on
`quotation_transfer_item` and `quotation_transfer`.

**Change:** the owner asked for negative prices to express a discount. V6 drops those three
constraints and `DocumentValidation` no longer rejects a negative unit price.

**What is kept:** `ck_sales_doc_amounts` still requires subtotal, tax and total to be zero or
more, so a discount cannot push a document below zero. The quantity must still be positive; a
discount is expressed as a price, not as a negative quantity. This system does not model credit
notes, and this migration does not create the possibility of one by accident.
## V7 - a transfer records the cash sale it produced

**Gap:** `quotation_transfer` recorded that a quotation was transferred, when, how and for how
much, but never which cash sale the transfer created. Nothing in the schema connected the two, so
neither document could say where it came from or where it went.

**Change:** V7 adds `cash_sale_id` with a foreign key to `sales_document`, and `TransferService`
sets it. A quotation can now list the bills it produced and a bill can name its quotation.

Transfers made before this migration keep a null link; the screens say so rather than guessing.
## Backup and Restore placed before sign-in

**Not in the specification.** CUBS_01 to CUBS_14 contain no backup or restore use case, so this is
a new capability rather than a missing one.

**Decision:** the owner asked for both operations to be available on the page in front of sign-in,
where anyone who can reach the screen may use them without credentials.

**Risk accepted:** restore replaces the entire database. Unauthenticated, it lets anyone overwrite
the data with an older or foreign file, with no credentials and no record of who did it. This was
put to the owner and the placement was confirmed.

**Mitigations, built with it:**
- a typed confirmation phrase before a restore, not a single click
- an automatic safety backup of the current database, taken before any restore
- gbak must exit successfully and the restored file must be present and substantial; the file is not opened and queried, which is the one check still missing
- a line in the application log naming the action, since the audit trail lives in the database
  being replaced
- a restart after a restore, so no screen keeps a stale connection
## V8 - a cash sale can be cancelled

**Spec:** CUBS_04 describes a cash sale moving CASH_SALES to PARTIALLY_PAID to PAID. Nothing
describes withdrawing a bill, and the handover schema allowed exactly six statuses.

**Change:** V8 drops and recreates `ck_sales_doc_status` with `CANCELLED`. Cancelling is offered as
a checkbox on the cash sale form. A cancelled bill stays in the register, because its number was
issued, but leaves the payment list and can no longer be saved.

**Refused:** a bill that a payment has knocked off cannot be cancelled. The knock-off would then
point at a document nobody owes. The payment has to be deleted first, which returns the bill to
Cash sales.

## The payment amount is capped at what is owed

**Spec:** CUBS_05 E-3 refuses an amount above the total outstanding of the selected bills, with an
error.

**Change:** the payment form treats the amount entered as **cash received**. Only
`min(received, outstanding)` is recorded, and the difference is displayed as change, the way a
counter works. E-3 is therefore never surfaced as a refusal; it is enforced as a cap in the form
before the service is called. `PaymentService` keeps its own check, so an overpayment still cannot
reach the database through any other path.

**Why:** the owner asked for the behaviour of the reference application - cash handed over may
exceed the bill, and change is returned. The recorded payment is what the bill owed, not what the
customer handed over.

## Printing does not use the operating system file association

**Not a rule change, an implementation note.** An earlier version printed by handing the PDF to
`Desktop.print`, which uses whatever program owns `.pdf`. On a machine where that was a
note-taking application with no print verb, printing failed while the platform still reported the
action as supported.

**Change:** pages are rasterised with PDFBox and printed through JavaFX, and the preview renders
inside the application. A PDF association can no longer break either one. The print dialog is
shown so the printer, copies and page range can be chosen.

### The print dialog belongs to CUBS, and the paper is named

**Reported in the field after 0.9.47.** Two faults arrived together: pressing Print did nothing but
sound the Windows warning tone, and a document printed from another PC came out inset by about
3 cm on every side although the preview was correct.

**Diagnosis.** The first was `PrinterJob.showPrintDialog`. On a machine whose default printer is a
virtual driver ("OneNote (Desktop)", port `nul:`) the platform dialog opened as an empty window and
stayed application-modal, so every click on the application only produced the warning sound. The
second was the consequence of never naming a paper: the A4 page was fitted into whatever printable
area the printer reported — 77 % on Letter stock with one-inch margins — and nothing said so. The
PDF itself was always correct A4 with a 14 mm margin.

**Change.** The dialog is now the application's own (`PrintDialogController`, `print-dialog.fxml`),
listing the installed printers and the paper each offers, with copies. The paper is chosen from the
document's own page box, the page's `/Rotate` is honoured so a half-page bill is treated as
landscape, and the page prints **at actual size**. A genuine paper mismatch is still fitted, but the
factor is stated to the operator instead of being absorbed. Temporary `cubs-print-*` and
`cubs-preview-*` files are deleted when the job or the preview window ends.

**Verified:** the dialog renders on the machine where the platform one was blank; 186 tests passed
at the time (223 today);
the arithmetic is pinned by `PrintPlacementTest`, including the 77 % Letter case that started this.

## V9 — references on a cash sale

**Departure:** the ERD defines `ref_1` and `ref_2` on the quotation table only. A cash sale raised
directly has no way to record the customer's own order or reference.

**Decision:** both columns are added to `sales_document`, nullable. They are **not copied from a
quotation** when one is transferred: a bill carries the references typed on it, the same way the
quotation carries its own.

**Migration:** `V9__cash_sale_references.sql`, additive and nullable, so existing bills and every
report that ignores the columns are unaffected.

## V10 - the printed terms belong to the document

**Departure:** the ERD has no place for payment terms, delivery terms, a validity statement or free
notes, and the samples print all four.

**Decision:** four nullable text columns on `sales_document`, entered on the document itself. They are
per document because one quotation may be valid a week and the next a month. The cash sale does not
capture them: a bill carries no printed terms.

## V11, V12, V13 - the simple layouts are seeded as templates

**Decision:** rather than replace the report engine, the four trade layouts are ordinary
`report_template` rows. That way the format dialog lists them beside the existing layouts, nothing is
forced on the operator, and the old layouts keep working unchanged.

`SimpleLayoutRenderer` draws them, because their furniture - the boxed party block, the amount in
words, the two signature areas, the receipt's allocation detail - is not a column list.

**Known divergence:** the half-page templates store `A5` but print rotated, so they produce
210 x 148 mm - half of A4 - rather than portrait A5. The supplied samples are Letter halved
(216 x 140 mm); the application is A4 based.

## V14, V15 - the running number is kept per period, and can be edited

**Departure:** the ERD gives `DocumentNumberSetting` a single `running_number`, and CUBS_09 treats
the counter as engine state: only the format is editable, and it is deliberately left alone when a
format changes. Two consequences followed. The counter was overwritten when its period rolled over,
so the previous period's last number was destroyed; and no screen could show which number sets a
format had used.

**Change:** V14 adds `document_number_counter`, one row per period. `period_start` is the 1st of the
month for a `MONTHLY` setting and 1 January for a `YEARLY` one - a date rather than a year/month
pair, because Firebird lets NULLs repeat in a unique index, so a nullable month column would have
allowed two yearly counters side by side. V15 backfills the period running now. `running_number` and
`last_reset_at` stay on `document_number_setting` as a mirror of the running period, so the list
screen and every existing query keep their meaning.

V14 and V15 are two files for the same reason V3 and V4 are: Firebird does not let a migration
insert into a table that the same migration created, because Flyway runs one script in one
transaction. The first attempt as a single file failed with `Table unknown; DOCUMENT_NUMBER_COUNTER`
even though the identical text runs cleanly through `isql`, which auto-commits DDL.

**Now editable:** Year, Month and Next Number of each period, on the document-number form. This is
the part that departs from CUBS_09, which described the format as the only editable thing.

**What keeps it safe:** a period cannot be moved onto a period that already has a counter, and a
next number whose rendered form already exists in `document_number_registry` is refused - which is
what preserves the promise both screens make, that a number already issued cannot come back. Only
the running and future periods are checked against the registry, because an earlier period can no
longer issue anything and editing it is a correction. Issuance still serialises on the setting row,
so this adds no second locking path.

**Not reconstructed:** periods before V14 have no row. Their last numbers were destroyed by the old
overwrite and cannot be recovered from the schema - `document_number_registry` keeps the issued
strings, not the periods they belonged to.

## V16 — the cheque number on a payment

**Departure:** the ERD has no place for the cheque a bill was paid with, although the printed
receipt already tells the customer the payment is "subject to clearing of cheque" with nothing to
clear against.

**Decision:** a nullable `payment.cheque_number`, entered on the payment form below the
description. Additive and nullable, so every payment already stored and every report that ignores
the column is unaffected. It is **not printed yet**; the receipt layouts are unchanged.

## The dialog after Save cash sale tenders for one bill

**Owners' instruction, 2026-12-13:** the payment dialog that opens when a cash sale is saved must
knock off that bill only, must not ask which bills to settle, and must not record a payment when
the customer pays nothing. A second instruction the same day fixed its contents: no customer,
description, document number, date, or cash-sale number and date — just the money and how it was
paid, laid out as Deposit / Paid / Change with a payment method and a cheque or card number.

**Change:**

- The dialog is a **separate pane** (`tenderPane`) from the payment page (`pagePane`) in the same
  FXML, so the page keeps its customer, description, number, date and knock-off grid untouched.
- The knock-off grid is **not shown** in that dialog. There is nothing to choose, so the payment
  can only ever be applied to the bill just saved, and the bill's number is not printed on screen
  either. The customer picker is locked for the same reason.
- **Deposit** is the bill's outstanding, **Paid** is what the operator types, **Change** is the
  difference; a part payment gets a "short by" line so the operator cannot miss that the bill
  stays partly paid.
- The primary button is **OK**. Only `min(paid, deposit)` is recorded and anything above it is
  change, so a tender above the bill is not an error. A paid amount of `0` records **no payment**
  and keeps the bill exactly as it was saved.
- **Cancel** (and the window's close button) means no payment *and no bill*: the cash sale is
  soft-deleted with an audit entry, and the operator is returned to the cash-sale form with
  everything they typed still in it, still an unsaved new bill, so they can correct it and save
  again.

**The payment takes the bill's own document number.** This is the traceability the owners asked
for: bill `CS-2612-0004` and its receipt carry one number, so the two can be matched by eye and by
search. `PaymentService.create(form, bills, reusedNumber)` copies a number that
`document_number_registry` already holds instead of issuing a new one — the registry's unique
constraint is what keeps "issued once" true, and no `PM-` number is consumed by a POS sale. A
number that was never issued is refused, so the third argument cannot be used to invent one.

Consequences, accepted: payments made from that dialog appear in the Payments list with `CS-…`
numbers; the PM series now advances only for payments recorded from Sales → Payments; and the
Official Receipt prints the bill's number rather than a `PM-` one.

**Cost, accepted:** the cancelled bill's number was already issued from the registry and is not
reused, so numbering skips that one; the audit trail shows the bill created and then deleted.
Creating the bill only after the tender dialog could not work, because a payment has to point at
a bill that exists.



## V17 - a cheque that bounced

**Departure:** the ERD has no concept of a failed payment. V16 recorded the cheque number; nothing
recorded that the cheque never cleared.

**Change:** `payment.is_bounced` and `payment.bounced_on`. Marking a payment bounced reverses its
knock-offs exactly as deleting it would - each bill's outstanding is restored and its status returns
to `CASH_SALES` or `PARTIALLY_PAID` - but the payment stays on the register, marked, because the
cheque did exist and failed. A new payment is recorded when the money arrives.

**Refused:** un-bouncing. Re-applying the old payment after those bills had been paid again would
count the same money twice, so the checkbox only goes one way.

**Migration:** `V17__payment_bounced_cheque.sql`, additive and defaulted; every payment already
stored is not bounced.

## V18 - the Standard layouts are retired

**Decision:** the legacy `Standard Quotation`, `Standard Cash Sale` and `Standard Payment Receipt`
layouts are removed, and the four Simple layouts take over as the system defaults for the three
affected document types. The Sales History `Standard` layout is deliberately left as it is.
Snapshots of documents already printed keep their stored layout; only the link to the removed
template is cleared (`document_print_snapshot.template_id = NULL`), so removing a template does
not break history. User-created layouts are untouched - the application gains **Remove** for
those only.

**Migration:** `V18__remove_standard_report_templates.sql`.

## V19, V20, V21, V22, V23 - the customer code

**Departure:** the ERD and CUBS_02 have no customer code at all. The owner asked for SQL
Accounting's behaviour: a new customer receives a code built from a prefix, the first letter of
the company name and a running number (`300-A0001`), unless the operator types one, and the
format is editable on an Options screen. CUBS has no Options screen and no control accounts, so
the prefix is a setting of its own instead of being taken from a Customer Control Account.

**Change:** `customer.customer_code VARCHAR(30)`, filled from `V20` for existing customers
(`300-<initial><next four digits>`, initial uppercase, a non-letter becoming `X`, assigned in
creation order) and made `NOT NULL` by `V21`, with a unique index. `V22` adds the singleton
`customer_code_setting` table holding the prefix (default `300`) and the format (default
`{PREFIX}-{NAME:1}{SEQ:4}`), seeded by `V23`. The default format gives `300-A0001`.

The migration is split into five files for the Firebird reason recorded under V3/V4 and V14/V15:
Flyway runs one script in one transaction, so a column cannot be backfilled in the script that
adds it, and a table cannot be seeded in the script that creates it.

**Format:** `{PREFIX}`, `{PREFIX:n}`, `{NAME}`, `{NAME:n}`, `{SEQ}` and `{SEQ:n}` - the token
style of `DocumentNumberFormat`, not SQL Accounting's `%3s-%1s%4d`. A format needs exactly one
running-number segment, and that segment needs at least four digits. The prefix is at most ten
characters and stored in upper case. `{NAME}` without a width means the first character of the
name. The Sample on the format screen uses the name `Testing Company` and the next unused
number, so a format is checked before it is saved.

**Where a number comes from:** there is no counter table. The next number is the highest
number already used by a customer whose code has the same rendered prefix-and-name part
(everything before and after `{SEQ}`), plus one. Inactive customers count, and a manually typed
code of the same shape counts whether or not it is padded. A manual code therefore moves the
series forward and a code already used cannot be issued again. Generation serialises on the
settings row; the unique index is the final backstop. The duplicate check on a typed code is
case-insensitive.

**Manual codes and edits:** a blank code on save generates the next one; a typed code is trimmed
and stored in upper case. After the customer is saved the code cannot be changed - the edit form
shows it read-only and an update ignores a supplied code. Customers → **Code format** edits the
prefix and format, previews the sample and records an audit entry; changing the format applies
to customers added afterwards, and existing codes are kept. The Customers list shows a Code
column and the list search matches the code as well as the name, phone and attention.

**Not done:** the code is not printed on quotations, bills or receipts yet; they still print the
customer name. A customer created through the service always gets a code, so importing old data
by hand keeps whatever code the importer gives each row.
