# Traceability — use case → code → screen → test

Every use case in `Use Case Spec.docx` maps to one package, design frames, and a test that
proves it. Frame IDs are from the approved Figma file `v3yyb7IsxMpyLmb5Vu9zc7`.

Status: **all fourteen use cases are implemented and covered by the suite.**
Current version **0.9.61** in source and the newest release (tag `v0.9.61`). The customer code
work (V19-V23) shipped in 0.9.60; report previews, SQL-style A4 layouts and the Customize Report
form changes ship in 0.9.61. Last refreshed **22 December 2026**; the suite
totals **239 tests**.
Counts below are per class, taken from `target/surefire-reports`, not estimated.

| Use case | Package | Design frames | Tests | Status |
|---|---|---|---|---|
| CUBS_01 Login User | `iam.auth` | `2:35`, `2:60`, `10:923`, `2:116` | `AuthServiceTest` (12), `PasswordPolicyTest` (6), `FirstRunServiceTest` (5) | **done** |
| CUBS_02 Manage Customer | `masterdata.customer` | `2:150`, `6:218` | `MasterDataServiceTest` (15), `CustomerCodeFormatTest` (6), `CustomerCodeServiceTest` (7) | **done** — auto-generated customer codes, see V19-V23 |
| CUBS_03 Open Quotation | `sales.quotation` | `2:593`, `6:370`, `7:264` | `SalesDocumentTest` (27) | **done** |
| CUBS_04 Open Cash Sales | `sales.cashsale` | `2:789`, `6:534` | `SalesDocumentTest` (27) | **done** — with the payment prompt, see below |
| CUBS_05 Knockoff Payment | `sales.payment` | `2:962`, `7:600` | `PaymentTest` (20) | **done** |
| CUBS_06 View Sales History | `reporting.history` | `6:698`, `7:701` | `SalesHistoryTest` (8) | **done** — Excel and PDF export |
| CUBS_07 Manage User | `iam.user` | `9:363`, `9:542`, `9:646` | `UiSmokeTest.rendersUsers`, `rendersUserForm` | **done** |
| CUBS_08 Manage Payment Type | `masterdata.paymenttype` | `9:663` | `MasterDataServiceTest` (15) | **done** |
| CUBS_09 Manage Document Number | `masterdata.documentnumber` | `9:817` | `DocumentNumberFormatTest` (8), `NumberGeneratorTest` (13) | **done** — counters are per period and editable, see V14/V15 |
| CUBS_10 Manage Company Profile | `masterdata.companyprofile` | `9:973` | `MasterDataServiceTest` (15) | **done** |
| CUBS_11 Manage User Access Control | `iam.access` | `9:1072` | `AccessControlServiceTest` (7) | **done** — one reading open, see deviations |
| CUBS_12 View Audit Trail | `iam.audit` | `9:1272` | `UiSmokeTest.rendersAuditTrail` | **done** — Excel and PDF export |
| CUBS_13 Transfer Quotation | `sales.transfer` | `7:431` | `SalesDocumentTest.transferRecordsTheLinkBothWays` | **done** — link recorded in V7 |
| CUBS_14 Customize Report | `reporting.template` | `9:1718` | `ReportTemplateTest` (18), `DocumentPrintTest` (20), `SimpleLayoutRendererTest` (3) | **done** — preview, print, PDF, stored ordering, A4 footer, row space, aligned half-length signatures and quotation terms below the total; the form omits the Group by, Sort by, Direction and Header controls |

Support classes: `CubsApplicationTests` (6) guards the schema, module codes and seed data;
`FormatsTest` (5) the money, quantity and date formatting; `DatabaseBackupTest` (5) backup,
staging and restore validation; `PrintPlacementTest` (7) how a page is placed on paper;
`SimpleLayoutRendererTest` (3) the twenty-row A4 writing area; `UiSmokeTest` (41) renders every
screen.

## Behaviour added after the specification

The specification describes what each use case does; several behaviours were added afterwards at
the owner's request and are part of the delivered system. Each has a record where the detail lives.

| Behaviour | Version | Where recorded |
|---|---|---|
| Documents are **cancelled**, never deleted; a cancelled bill leaves the outstanding list | 0.8.0 | `deviations.md` (V8), `SalesDocumentStatus` |
| Saving a **cash sale prompts for payment** straight away | 0.8.0 | `CashSaleFormController`, `PaymentFormController.startForBill` |
| A payment records **only the bill's outstanding**; anything above it is change | 0.8.0 | `deviations.md` (E-3 cap) |
| Saved documents open **read-only** until Edit is pressed; New / Edit / Cancel on every document | 0.8.0 | form controllers, `applyMode()` |
| **Printing** rasterises the PDF and sends it through JavaFX, with a printer chooser and an in-app preview | 0.8.0 | `DocumentPrinter`, `DocumentPrintService` |
| **Discard guard** on Cancel and Back; a view-only line on locked documents | 0.9.3 | `docs/usability-evaluation.md` |
| **Empty states, toolbar layout and copy** fixes from the usability evaluation | 0.9.3, 0.9.4 | `docs/usability-evaluation.md` |
| **Terms on a document**: payment terms, delivery terms, validity and notes, printed by the simple layouts | 0.9.29 (V10) | `deviations.md` |
| **Four simple trade layouts** — quotation A4, cash sale A4, cash sale half (A5 landscape), official receipt — chosen in the format dialog | 0.9.29 - 0.9.39 | `SimpleLayoutRenderer`, `deviations.md` |
| **Format dialog** before Preview, Print and Save PDF | 0.9.9 | `PrintFormatController` |
| **Cash sale references** beside the number and date | 0.9.22 (V9) | `deviations.md` |
| **Dates as dd/MM/yyyy** and the currency named once in a column heading | 0.9.32 | `Formats` |
| **Dashboard quick actions** and the closing prompt with Backup / Close / Cancel | 0.9.37, 0.9.38 | `DashboardController`, `CubsApplication` |
| **Dashboard states the four counts and the actions only** — the database panel was removed, being diagnostics rather than operator information | 0.9.38 | `dashboard.fxml` |
| **One installer product identity** — `--win-upgrade-uuid` pinned, so an upgrade replaces the previous install instead of registering beside it | 0.9.41 | `package.ps1` |
| **The build launches the app-image it deploys**, not only the trimmed runtime | 0.9.41 | `package.ps1` verify step |
| **`cubs-diagnose.cmd`** ships beside the launcher and reports the real error | 0.9.41 | `packaging/cubs-diagnose.cmd` |
| **A portable copy** — `CUBS-<version>-portable.zip`, no installer, no registry, no administrator | 0.9.42 | `package.ps1`, `START-HERE.txt` |
| **An unreachable database is explained**, in a window naming the path, the reason and three ways forward, instead of the launcher's "Failed to launch JVM" | 0.9.43 | `CubsApplication.showStartupFailure` |
| **Database location is configuration**: `CUBS_DB_HOST`, `CUBS_DB_PORT`, `CUBS_DB_FILE` | 0.9.43 | `application.yml`, `docs/client-install.md` |
| **The database creates itself** from an empty UTF8 seed on a machine that has none | 0.9.44 | `DatabaseBootstrap`, `db/seed/CUBS-EMPTY.FDB` |
| **The running number is kept per period** — one row per month or year, so a finished period keeps its last number instead of being overwritten | 0.9.46 (V14, V15) | `deviations.md`, `DocumentNumberCounter` |
| **Number sets are shown and edited** — Year, Month and Next Number per period with a live Sample, refusing a number that was already issued | 0.9.46 | `DocumentNumberFormController`, `DocumentNumberService.updateCounter` |
| **CUBS opens maximized**, keeping the Minimize, Maximize and Close buttons (maximized, not full screen, which would hide them) | 0.9.46 | `SceneRouter.start` |
| **The print dialog is the application's own** — printer, paper and copies — because the platform dialog opened blank under a virtual printer and held the app modal | 0.9.49 | `PrintDialogController`, `deviations.md` |
| **A document prints at actual size on its own paper**; a genuine paper mismatch is fitted and the factor reported instead of shrinking the page silently | 0.9.49 | `DocumentPrinter.plan`, `PrintPlacementTest` |
| **The quotation totals show the status, not a tax row** — the specification defines no tax, so the screen stops implying one and the quotation reads like the cash sale | 0.9.52 | `quotation-form.fxml` |
| **A saved document's Document card is frozen while viewing** — number, date, validity and references can no longer be typed into with no Save on offer | 0.9.52 | `QuotationFormController.applyMode`, `CashSaleFormController.applyMode` |
| **A bounced cheque puts its bills back into arrears** — the knock-offs are reversed and a new payment is required when the money arrives; a bounce cannot be undone | 0.9.53 (V17) | `PaymentService.bounce`, `deviations.md` |
| **Saving a cash sale asks for the money only** — Deposit, Paid, Change, payment method and a cheque or card number for that one bill, with no customer, description, number, date or bill grid on screen | 0.9.50 | `PaymentFormController`, `payment-form.fxml`, `deviations.md` |
| **Each sales list filters in its column headers** - a box under every heading and a date picker on the date columns, surviving a refresh | 0.9.54 | `TableFilters` |
| **Filters live entirely in the table** - the toolbar search box and status list are gone, and each sales list narrows by its own column headers, with a status list in the Status heading | 0.9.55 | `TableFilters` |
| **A payment's date and bounced tick are editable only in Edit** - the Document card is frozen while viewing, so no date is chosen that Save would not keep | 0.9.56 | `PaymentFormController.applyMode` |
| **The sidebar groups its second half into Tools, Business and Settings** - collapsible headings that open onto their items, closed until needed, and opening by themselves when their page is active | 0.9.57 | `ModuleCode.Section`, `ShellController` |
| **A status filter shows several statuses at once** - tick boxes rather than a single-choice list, so two statuses can be reviewed together | 0.9.56 | `TableFilters` |
| **A payment taken at the counter carries the bill's number**, so bill, payment and receipt match; the PM series still numbers payments recorded from Sales → Payments | 0.9.50 | `PaymentService.create`, `Payment` |
| **The cheque or card number is kept with the payment** | 0.9.50 (V16) | `Payment.chequeNumber`, `deviations.md` |
| **The print preview fills the screen and zooms** — 25/50/75/100% of the page's own size, Esc closes it | 0.9.50 | `DocumentPrinter`, `UiSmokeTest` |
| **The obsolete Standard quotation, cash sale and receipt layouts are retired** — system layouts cannot be removed; user-created layouts gain Remove, and Sales History keeps its Standard layout | 0.9.59 (V18) | `V18__remove_standard_report_templates.sql`, `ReportTemplateService.remove`, `CustomizeReportController` |
| **Customer codes follow a format** — prefix, name initial and a running number per initial (default `{PREFIX}-{NAME:1}{SEQ:4}` with prefix `300`, so `300-A0001`); a blank code on save generates the next one, a typed code is kept, existing customers are backfilled, and Tools → Customer Code previews and edits the format | 0.9.60 (V19-V23) | `deviations.md`, `CustomerCodeFormat`, `CustomerCodeService` |
| **Customer Code moves to Tools** — the customer code format opens from the Tools sidebar as Customer Code instead of the Customers toolbar, and remains gated by the Customer edit right | 0.9.61 | `ShellController`, `SceneRouter.showCustomerCode`, `UiSmokeTest` |
| **Payments list carries a Status column** — a payment reads `Paid`, `Bounced` or `Draft` from its own record, and the Status filter narrows by that label | 0.9.60 | `Payment.statusLabel`, `PaymentController`, `payments.fxml` |
| **Lists show the issued customer name and Cash Sale references** — Cash Sales and Sales History show the issued snapshot name and Ref 1 / Ref 2 columns; the New payment bill grid shows Ref 1, Ref 2 and Issued to, and Sales History export and print carry the references | 0.9.60 | `CashSaleController`, `SalesHistoryService`, `PaymentFormController`, `ReportField`, `DocumentPrintService` |
| **Sales History shows bounced payments as Bounced** — a bounced cheque payment keeps its row and reads `Bounced` in the Status column; the status list filters to it, and `Paid` excludes it | 0.9.60 | `Payment.statusLabel`, `SalesHistoryService`, `SalesHistoryController` |
| **Customize Report previews the selected layout** — the Preview button renders the layout chosen in the format picker (including the four simple trade layouts) with sample data in the application's own zoomable preview window, instead of opening the most recent record in the OS PDF viewer | 0.9.61 | `CustomizeReportController.onPreview`, `DocumentPrintService.previewTemplate`, `DocumentPrintTest`, `UiSmokeTest.customizeReportPreviewUsesTheSelectedTemplate` |
| **Simple A4 trade forms reserve writing space and print an editable footer** — the Simple quotation and cash sale A4 layouts keep at least twenty item rows, and the template footer prints as the quotation closing message (B) or the cash-sale terms (D) between the total and signature; the style is saved with the template through Save as new template and rename; the two quotation signature lines sit on the same row, each half as long as its half-page cell; the quotation terms sit below the total with no rule before the closing message | 0.9.61 (V24) | `SimpleLayoutRenderer`, `DocumentPrintService`, `ReportTemplateService`, `V24__simple_layout_footer.sql`, `DocumentPrintTest`, `ReportTemplateTest`, `SimpleLayoutRendererTest` |
| **Customize Report form omits the ordering controls** — Group by, Sort by and Direction are no longer shown; saving or copying a layout keeps its stored grouping, sorting field and direction unchanged, and reports continue to apply them | 0.9.61 | `CustomizeReportController`, `customize-report.fxml`, `UiSmokeTest.rendersCustomizeReport` |
| **Customize Report form omits the header field** — no Header label or text field is shown; saving or copying a layout keeps its stored `header_text` unchanged, and the Simple trade layouts do not print template header text | 0.9.61 | `CustomizeReportController`, `customize-report.fxml`, `UiSmokeTest.rendersCustomizeReport` |

## How the application is delivered

The product is one build with two packages and two database modes. Nothing in the application code
differs between them; only configuration does.

| Question | Answer |
|---|---|
| What does a customer receive? | `CUBS-<version>.exe` (per-user installer, Start-menu shortcut) or `CUBS-<version>-portable.zip` (extract, run, delete to remove) |
| What must be installed first? | Firebird 5.0 for a server database. Nothing at all for the single-PC case: the database is created from the seed on first start |
| Where does the data live? | `CUBS_DB_FILE`, default `C:/Data/CUBS/CUBS.FDB`; host and port from `CUBS_DB_HOST` / `CUBS_DB_PORT` |
| How is creation turned off? | `CUBS_DB_CREATE=false` |
| How is a broken start diagnosed? | `cubs-diagnose.cmd` in the install or portable folder |

**Not yet built:** a true *embedded* mode — Firebird's engine bundled inside CUBS, so a single PC
needs no Firebird installation at all. Today "no installation" means Firebird installed once and
CUBS creating its own empty database; the engine itself still comes from the Firebird installer.
That work is scoped in the embedded spike and depends on replacing `gbak.exe` with Jaybird's backup
manager, because an embedded deployment has no `gbak.exe` to call.

## Interface history — read this before restyling

The screens were redesigned twice and both attempts were withdrawn. What ships today is the
**approved Figma look** (cards, cobalt accents, generous spacing) with the 0.8.0 layout.

| Attempt | Version | Outcome |
|---|---|---|
| Dense "classic accounting" skin, flat panels and grey grids | 0.9.0 | Withdrawn at 0.9.1 — the owner found it less convenient to use |
| Invoice-editor layout with tabs and in-grid editing | never released | Abandoned during 0.9.0: a line only committed on Enter, so half-typed work was lost |

Both remain reachable in history — `git show 2410641` for the classic skin, and the commit after
it for the editor layout — so a future attempt can start from working code instead of a blank page.
The lesson worth keeping: the owner judged the **layout** acceptable and the **skin** not, so
visual changes should be proposed separately from structural ones.

## Screens delivered

Every list screen has its form on its own page, which is how the design frames draw them.

| Screen | FXML | Test | Screenshot |
|---|---|---|---|
| First-run administrator setup | `first-run.fxml` | `rendersFirstRun` | `target/ui/first-run.png` |
| Sign in (CUBS_01) | `login.fxml` | `rendersLogin` | `target/ui/login.png` |
| Set a new password (CUBS_01 A-1) | `change-password.fxml` | `rendersChangePassword` | `target/ui/change-password.png` |
| Application shell, nav filtered by rights | `shell.fxml` | `rendersShell` | `target/ui/shell.png` |
| Dashboard | `dashboard.fxml` | `rendersDashboard` | `target/ui/dashboard.png` |
| Customers list (CUBS_02) | `customers.fxml` | `rendersCustomers` | `target/ui/customers.png` |
| Customer form (CUBS_02) | `customer-form.fxml` | `rendersCustomerForm` | `target/ui/customer-form.png` |
| Customer code format (CUBS_02) | `customer-code-format.fxml` | `rendersCustomerCodeFormat` | `target/ui/customer-code-format.png` |
| Quotations list (CUBS_03) | `quotations.fxml` | `rendersQuotations` | `target/ui/quotations.png` |
| Quotation form (CUBS_03) | `quotation-form.fxml` | `rendersQuotationForm` | `target/ui/quotation-form.png` |
| Cash sales list (CUBS_04) | `cash-sales.fxml` | `rendersCashSales` | `target/ui/cash-sales.png` |
| Cash sale form (CUBS_04) | `cash-sale-form.fxml` | `rendersCashSaleForm` | `target/ui/cash-sale-form.png` |
| Payments list (CUBS_05) | `payments.fxml` | `rendersPayments` | `target/ui/payments.png` |
| Payment form, knock-off grid (CUBS_05) | `payment-form.fxml` | `rendersPaymentForm` | `target/ui/payment-form.png` |
| Sales history, filtered (CUBS_06) | `sales-history.fxml` | `rendersSalesHistory` | `target/ui/sales-history.png` |
| Transfer to cash sales (CUBS_13) | `transfer.fxml` | `rendersTransfer` | `target/ui/transfer.png` |
| Users list (CUBS_07) | `users.fxml` | `rendersUsers` | `target/ui/users.png` |
| User form (CUBS_07) | `user-form.fxml` | `rendersUserForm` | `target/ui/user-form.png` |
| Payment types list (CUBS_08) | `payment-types.fxml` | `rendersPaymentTypes` | `target/ui/payment-types.png` |
| Payment type form (CUBS_08) | `payment-type-form.fxml` | `rendersPaymentTypeForm` | `target/ui/payment-type-form.png` |
| Document numbers list (CUBS_09) | `document-numbers.fxml` | `rendersDocumentNumbers` | `target/ui/document-numbers.png` |
| Document number form (CUBS_09) | `document-number-form.fxml` | `rendersDocumentNumberForm` | `target/ui/document-number-form.png` |
| Company profile (CUBS_10) | `company-profile.fxml` | `rendersCompanyProfile` | `target/ui/company-profile.png` |
| Access control, two matrices (CUBS_11) | `access-control.fxml` | `rendersAccessControl` | `target/ui/access-control.png` |
| Audit trail, filtered (CUBS_12) | `audit-trail.fxml` | `rendersAuditTrail` | `target/ui/audit-trail.png` |
| Customize report (CUBS_14) | `customize-report.fxml` | `rendersCustomizeReport` | `target/ui/customize-report.png` |
| Backup and restore, before sign-in | `backup-restore.fxml` | `rendersBackupRestore` | `target/ui/backup-restore.png` |
| Module placeholder | `placeholder.fxml` | `rendersPlaceholder` | `target/ui/placeholder.png` |

The placeholder screen is **not reachable**: every `ModuleCode` has its own case in
`SceneRouter.viewFor`, so nothing falls through to the default branch. It stays as the landing
point for a future module and is exercised by the render test only.

## Reference documents

| Document | Holds |
|---|---|
| `docs/schema/deviations.md` | Every accepted departure from the spec or ERD, with the migration that makes it |
| `docs/usability-evaluation.md` | Every reachable screen against Nielsen's ten heuristics, severities and status; evaluated at 0.9.2, so screens added since are not in it |
| `docs/operator-guide.md` | Install, backup, restore and troubleshooting for the person running it |
| `docs/traceability.md` | This file |
| `docs/adr/0001-database-firebird.md` | Why Firebird, and what it cost |
| `docs/adr/0002-packaging.md` | Why jpackage/jlink, and the trimmed-runtime trap |
| `docs/ERD-CUBS-Page-3.jpg` | The ERD as supplied |

## Still outstanding

- **Audit retention purge.** `AuditQueryService.expiredBefore()` can compute what is older than
  twelve months, but nothing deletes it: destroying audit data should be an explicit decision.
- **E-mail delivery of credentials.** Implemented and wired, but no SMTP account has been supplied,
  so it writes to the log. The reset dialog always shows the temporary password as well.
- **The CUBS_11 E-1 reading** is still recorded as awaiting the owner's confirmation in
  `docs/schema/deviations.md`.
- **Restore is proven, not shipped-blind.** Rehearsed on 9 December 2026 against a scratch database:
  gbak backup (0.14 MB), restore to a new file (3.86 MB), then the installed application started
  against the restored copy in 8 seconds. Row counts matched the source in every table —
  `APP_USER` 1, `CUSTOMER` 1, `SALES_DOCUMENT` 4, `DOCUMENT_LINE_ITEM` 13, `PAYMENT` 1,
  `PAYMENT_KNOCKOFF` 1, `REPORT_TEMPLATE` 5, `AUDIT_TRAIL` 42, Flyway at V8. The scratch database was
  deleted afterwards; the development database was read, never written.
- **The installer is unsigned**, so Windows SmartScreen warns on first run. Signing needs a
  certificate the owner has not supplied.
- **Five usability findings remain open** — two minor and three cosmetic, each listed with its
  screen and fix in `docs/usability-evaluation.md`. They are deliberately left until those screens
  are next touched.
- **Embedded Firebird is scoped, not built.** A single-PC customer still needs the Firebird 5
  installer before CUBS can create its database. Bundling the engine (~42 MB of `fbclient`,
  `engine13`, ICU and `fbintl`) would remove that step; the blocker is that the current backup path
  calls `gbak.exe`, which an embedded deployment does not have.
- **No import path.** Existing data from another system cannot be loaded except by hand in the
  application. Competitors win or lose on this, and it is the cheapest integration to build.
- **No external integration surface.** There is no REST layer and no SDK, so a POS or e-commerce
  link would require reading the database directly, which the application's own rules assume nobody
  does. This is the largest functional gap against SQL Accounting.

## Build guard

`package.ps1` verifies the **trimmed** runtime before reporting success: a `--self-test` mode in
`CubsLauncher` exercises fourteen probes (JavaFX, OpenPDF, PDFBox, POI, javamail, Firebird, BCrypt,
Spring, and the `jdk.crypto.ec`, `java.scripting`, `java.net.http`, `java.security.sasl` modules),
then the build launches the application and requires a window titled `CUBS`.

This exists because release 0.7.1 shipped a runtime missing `java.scripting` and could not start,
while every test passed on the development JDK. Green tests on a full JDK say nothing about the
trimmed runtime.

## Vocabulary note

Audit rows written by the discarded Phase 1 prototype use different codes (`SECURITY`,
`LOGIN_SUCCESS`). Current code writes `USER_MANAGEMENT`, `LOGIN`. `AuditLabels` falls back to the
raw value for anything unrecognised, so those rows still display; they cannot be filtered by
module, because they are not one of the 13 modules.

## Module codes

`ModuleCode` is the single declaration of the 13 modules, and its constant names are exactly the
`module_code` values written by `V2__seed.sql`.
`CubsApplicationTests.moduleCodesAndSeedDoNotDrift` fails the build if either side changes
without the other.

## Schema migrations

| Version | Purpose |
|---|---|
| V1 | The ERD as specified |
| V2 | Seed data: 13 modules, roles, rights, document formats, payment types |
| V3, V4 | Customer snapshot on documents |
| V5 | Customer phone becomes optional |
| V6 | Negative unit price, so a discount is a line |
| V7 | Transfer provenance between a quotation and its bills |
| V8 | `CANCELLED` added to the status constraint |
| V9 | `ref_1`, `ref_2` on `cash_sale` |
| V10 | `payment_terms`, `delivery_terms`, `validity_text`, `notes_text` on `sales_document` |
| V11 | `Simple Quotation` template |
| V12 | `Simple Cash Sale` and `Simple Cash Sale - Half` templates |
| V13 | `Simple Official Receipt` template |
| V14 | `document_number_counter`: one running counter per period, so a finished period keeps its number |
| V15 | Backfill the period running now from the old single counter |
| V16 | `payment.cheque_number`: the cheque or card number on a payment |
| V17 | `payment.is_bounced` and `payment.bounced_on`: a bounced cheque reverses its knock-offs |
| V18 | Retire the Standard quotation, cash sale and receipt templates; Simple layouts become the defaults |
| V19 | `customer.customer_code` column and a unique index |
| V20 | Backfill codes for existing customers from the first letter of the name |
| V21 | `customer_code` becomes required |
| V22 | `customer_code_setting` singleton table, holding the prefix and format |
| V23 | Default customer code setting: prefix `300`, format `{PREFIX}-{NAME:1}{SEQ:4}` |
| V24 | Default closing message (B) and terms (D) for the two system Simple A4 layouts |
