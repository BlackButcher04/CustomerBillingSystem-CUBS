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
Get-FileHash .\CUBS-0.9.4.exe -Algorithm SHA256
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
3. **Cash sale** — the bill itself. Saving it opens the payment prompt straight away.
4. **Payment** — knocks off the bills you tick. Entering more cash than the bill owes is allowed;
   the extra is **change**, and only the bill's outstanding amount is ever recorded.

A saved document opens **read only** — its fields are greyed and Save is disabled. Press **Edit** to
change it. A document you have transferred or that a payment has knocked off cannot be edited.

**Cancelling a bill** (the *Cancelled* checkbox) is not deleting it. The number was issued, so the
bill stays in the list, marked cancelled, and drops out of the payment screen's outstanding list.

## Printing

All documents can be **printed** through the Windows printer dialog, **previewed** on screen first,
or saved as a **PDF**. The preview and print buttons render the same PDF the report engine produces,
so what you see is what prints. If printing fails, use **Save PDF** and print that file from any
viewer.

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
