# CUBS — operator guide

For the person running the system in an office, not for the developer. The developer notes are in
`docs/traceability.md`.

## What it needs

- Windows 10 or 11, 64-bit
- **Firebird 5** installed as a service on the same machine (default port 3050)
- The database file, normally `C:\Data\CUBS\CUBS.FDB`

CUBS does not need Java installed. The runtime is inside its own folder.

## Installing

Run `CUBS-<version>.exe`.

Windows will show **"Windows protected your PC"** the first time, because the installer is not
signed. Click **More info**, then **Run anyway**. This happens once per machine.

Before running it, confirm the file is the one that was published: open
`SHA256SUMS.txt` from the same release and compare with the file's hash:

```powershell
Get-FileHash .\CUBS-0.9.40.exe -Algorithm SHA256
```

CUBS installs per user into `%LOCALAPPDATA%\CUBS`. It does not need administrator rights and does
not change anything outside that folder.

## First run

The first run asks for the administrator account, because the database has none yet. There is no
default password — choose one only you know, at least 8 characters with an upper case letter, a
lower case letter and a digit.

Every sign-in, failure, password change and document action is recorded in the Audit Trail.

## Daily work

The order is always **quotation → cash sale → payment**.

1. **Quotation** — an offer to a customer. Editable until it is transferred.
2. **Transfer to cash sales** — turns (part of) a quotation into a bill.
3. **Cash sale** — the bill itself. Saving it opens the payment window straight away, already
   pointed at the bill you just saved.
4. **Payment** — the window shows what the bill still owes (**Deposit**), what the customer hands
   over (**Paid**) and what comes back (**Change**), with the payment method and a cheque or card
   number. Only the bill's outstanding amount is ever recorded, so handing over more than that is
   not an error — the difference is change. **Paid** of `0` records nothing and keeps the bill as
   saved. **Cancel** means no payment and no bill: the cash sale is withdrawn and the form keeps
   what you typed, so a mistake is corrected rather than left in the register. The payment takes the
   bill's own number, so the bill and its receipt match — it is listed under *Sales → Payments*.

A saved document opens **read only** — its fields are greyed and Save is disabled. Press **Edit** to
change it. A document you have transferred or that a payment has knocked off cannot be edited.

**Cancelling a bill** (the *Cancelled* checkbox) is not deleting it. The number was issued, so the
bill stays in the list, marked cancelled, and drops out of the payment screen's outstanding list.

## Customer codes

A customer gets its code automatically when it is saved, unless you type one.

- **New customer** - leave the **Customer code** box blank and the system assigns the next code
  when you press Save: the prefix, the first letter of the company name and a running number,
  for example `300-A0001`. Names starting with the same letter share a series, so the next
  Acme customer is `300-A0002`.
- **Your own code** - type it on the new form and that code is kept (spaces trimmed, letters
  stored in capitals). A code already used by another customer is refused.
- After saving, the code is read-only. The **Customers** list shows it in the Code column, and
  the search box matches the code as well as the name, phone and attention.

### Changing the code format

In the **Tools** group of the sidebar, choose **Customer Code** (requires edit rights for
Customers).

- **Prefix** - the fixed leading text, default `300`, up to 10 characters, stored in capitals.
- **Format** - the built-in placeholders:
  - `{PREFIX}` or `{PREFIX:n}` - the prefix, or its first n characters;
  - `{NAME}` or `{NAME:n}` - the first letter of the company name, or its first n letters, in capitals;
  - `{SEQ}` or `{SEQ:n}` - the running number padded to n digits (at least 4).
  A format has exactly one running-number segment. The default is `{PREFIX}-{NAME:1}{SEQ:4}`.
- **Sample** - updates as you type, using the company name "Testing Company" and the next
  unused number.
- **Save format** - applies to customers added afterwards. Existing codes are not changed or
  renumbered. A format change is recorded in the Audit Trail.

The running number is counted from the codes that already exist for that prefix and name part,
including inactive customers and manually typed codes of the same shape; the series never goes
backwards. Customers that existed before codes were introduced were given
`300-<first letter><number>` in creation order and are never renumbered.

## Printing

All documents can be **previewed** on screen, **printed**, or saved as a **PDF**. Preview, Print and
Save PDF all render the same PDF the report engine produces, so what you see is what prints.

**Preview** opens filling the screen with the page at its own size. The **Zoom** box at the bottom
left offers 25%, 50% and 75% of that, to see more of the page at once; **Esc** or **Close** closes
the window.

**Print** asks on CUBS's own dialog — printer, paper and copies — and prints at actual size on the
document's own paper. If a printer has no such paper the page is fitted to it and the factor is
stated. If printing fails, use **Save PDF** and print that file from any viewer.

## Backup

**Do this daily.** Backup writes a copy of the database to a file you choose, and it is safe to run
while people are working: the copy is a consistent snapshot, not a half-written file.

Backups are taken with `gbak`, which ships with Firebird. Keep the files somewhere other than the
machine's system drive — a network share or an external disk.

## Restore

Restore is only available **before sign-in** — from the sign-in screen choose *Backup / restore
database*, or start the application when the database is missing. It runs before the database is
open, because Firebird holds the file while the system is in use.

Restoring **replaces the whole database**, so you are asked to type a confirmation word first. The
database that was there is kept beside it as `.before-restore`, so a mistake can be undone.

A backup and a restore were rehearsed on 9 December 2026: the restored copy had identical row
counts in every table, and the application started against it.

## When something goes wrong

| Symptom | What to do |
|---|---|
| "Firebird is not reachable" or the app will not start | Check the Firebird 5 service is running (`services.msc`, look for *Firebird Server – DefaultInstance*) |
| Database file missing | Restore from your most recent backup, or reinstall |
| Someone is locked out | An administrator resets the password from **Users → Reset password**; the system shows a temporary password to hand over |
| A document is wrong | Cancel it and issue a new one. Nothing is deleted, so the paper trail stays intact |
| Anything else | Send `%LOCALAPPDATA%\CUBS\logs\cubs.log` to whoever supports the system — it records the error and what led to it |

## Known limitations

- **The installer is unsigned.** SmartScreen warns once per machine; see *Installing*.
- **E-mail is not configured.** When an administrator resets a password, the temporary password is
  written to the log rather than e-mailed, and also shown on screen. Do not rely on e-mail.
- **Audit rows are never deleted.** The specification asks for twelve months of retention; nothing
  purges older rows yet, by decision, because destroying audit data should be deliberate.
- **No tax, no credit notes, no multi-currency.** The specification defines none of these, so they
  are absent rather than hidden.
- **Customer search is limited to 18 characters.** A longer search term fails on the Firebird
  lookup; use a shorter term. The lookup searches customer code, name, phone and attention.
## Choosing a print format

**Preview**, **Print** and **Save PDF** all ask which format to use first. The window lists the
layouts available for that document type, marks the default, and remembers nothing between clicks:
choose each time.

  Simple Quotation                                  A4
  Simple Cash Sale                                  A4
  Simple Cash Sale - Half                           A5, landscape - half of A4
  Simple Official Receipt                           A5, landscape - with the bills it settled

On the two **Simple** A4 layouts the item table always leaves room for at least twenty rows, so
the printed form can be filled in by hand; a longer document continues onto another page. The
**Footer** set on **Customize Report** prints between the total and the signature: it is the
closing message on a quotation and the terms on a cash sale. To change it, select the layout on
**Customize Report**, use **Save as new template** for a system layout, and edit the **Footer**
box - it is multi-line, so Enter starts a new line. The default closing message and terms are
already filled in for the system Simple A4 layouts.
On the Simple quotation, the printed terms sit on the row below the total, and no rule runs
between those terms and the closing message.

The obsolete **Standard** quotation, cash sale and receipt layouts have been retired. **Sales
History** keeps its Standard layout. System layouts cannot be changed or removed; on **Customize
Report**, use **Remove** only on a layout you created. Layouts you created remain in the list until
you remove them. Whatever is chosen is recorded with the print, so a document printed last month
keeps the shape it was issued in.

## Printed terms

A quotation carries its own **Printed terms** - payment terms, delivery terms, validity and notes -
on the **Terms** tab beside Customer. They print on the simple quotation layout and differ from one
quotation to the next. A cash sale has no such tab: a bill states what is owed, not the terms of an
offer. A bill transferred from a quotation does **not** inherit that quotation's terms.

## The dashboard

The counts show what the workspace holds. The four tiles start the work most often begun here:
Create Customer, Create Quotation, Create Cash Sales and Knockoff Bill. Each opens the form already
in a new document, so nothing has to be found in a list first.

The version, Firebird, Java and JavaFX versions sit at the foot of the sidebar.

## Closing the application

Closing asks before it goes:

- **Close** - leaves.
- **Backup...** - writes a gbak file where you choose, confirms the path, and **stays open**. Use it
  when the reminder to back up catches you unprepared.
- **Cancel** - returns to the work.

If the application will not close, press Cancel and use Backup... first; nothing is lost by staying.

## When the database cannot be reached

CUBS opens a window of its own when Firebird is missing, stopped, or the database file is not where
it expects: it names the path it tried, the reason the connection failed, and the three ways
forward. Nothing is lost and nothing is written.

`Failed to launch JVM` belongs to the past: it came from the Windows launcher whenever startup
failed, and said nothing about the cause.

The three ways forward, in the words of that window:

1. install Firebird 5 and create the database, then open CUBS again;
2. point CUBS at an existing database with **CUBS_DB_FILE** (and **CUBS_DB_HOST** if it lives on
   another machine), then start it again;
3. staged restore from a backup.

Full instructions for a new PC are in **docs/client-install.md**.

## A new machine needs only Firebird

Since 0.9.44 CUBS creates its own empty database when the configured file is absent: it copies a
UTF8 seed into place before connecting, applies all migrations, and opens the first-run screen. Give
a customer PC Firebird 5 and the application, and nothing else.

The creation happens only when the file is missing - CUBS never replaces a database it cannot read,
because that would be a problem to report, not to overwrite. Set `CUBS_DB_CREATE=false` to disable
it, and `CUBS_DB_HOST` to anywhere other than this machine to skip it, since a local process cannot
write another machine's disk.
