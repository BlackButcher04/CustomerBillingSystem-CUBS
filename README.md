# CUBS - Customer Billing System

A desktop billing system for a single company: quotations, cash sales, quotation transfer,
knockoff payments, sales history, reporting and print, with role-based access control and a
12-month audit trail.

**Java 21 | JavaFX 21 | Spring Boot 3.5 | Firebird 5**

> This README is deliberately ASCII-only. An earlier edit round-tripped through a tool that
> decoded UTF-8 as Windows-1252 and turned every em dash into mojibake; plain ASCII removes
> that failure mode from the file most likely to be opened in a random editor.

## Status

**Twelve of the fourteen use cases are implemented, tested and reachable from the running
application. CUBS_14 is deferred.**

| Use case | State |
|---|---|
| CUBS_01 Login, lockout, forced password change | done |
| CUBS_02 Customers | done; customer codes auto-generated from an editable format (V19-V23) |
| CUBS_03 Quotations | done |
| CUBS_04 Cash sales | done |
| CUBS_05 Knockoff payments | done |
| CUBS_06 Sales history | done; Excel export done, PDF outstanding |
| CUBS_07 Users | done |
| CUBS_08 Payment types | done |
| CUBS_09 Document numbers, with the shared numbering engine | done |
| CUBS_10 Company profile | done |
| CUBS_11 Access control | done |
| CUBS_12 Audit trail | done; Excel export done, PDF outstanding |
| CUBS_13 Transfer quotation | done |
| CUBS_14 Customize report | **deferred** |

223 automated tests cover the rules the specification states literally: the lockout window,
the eight exceptional-flow messages, the password policy, the access-control clamping, the
numbering sequence and its period reset, the customer code format and its per-initial running
number, the transfer arithmetic, the payment allocation order and its reversal, and the record caps.

### What is deferred, and why

- **CUBS_14 Customize Report** in full: report templates, column selection, grouping, sorting,
  paper sizes and the print pipeline. It is the largest single use case and needs a document
  layout engine.
- **PDF export** for Sales History and the Audit Trail. Excel export is implemented through one
  shared writer; PDF needs the same layout engine as CUBS_14, so they belong together.
- **E-mail delivery** of credentials: no SMTP account has been supplied. `CredentialDelivery`
  logs instead, and the reset dialog shows the temporary password for the administrator.

`docs/traceability.md` records every use case against its package, design frame and test.

The first administrator is created **interactively**, on the first start against an empty
database: the application opens a setup screen instead of sign-in and asks for a full name,
username, e-mail and a password you choose. There is no default account and no published
password anywhere in this repository.

An existing database that already holds accounts is unaffected: it opens on the normal sign-in
screen, and further administrators are created through Manage User.
## Requirements

| Tool | Version used |
|---|---|
| JDK | 21.0.13 (`jpackage` and `jlink` are required for packaging) |
| Firebird | 5.0.4, server mode |
| Maven | 3.9+ (or the bundled `mvnw`) |

Set `JAVA_HOME` to the JDK before building, so `jpackage` and `jlink` are on the path.

## Database

| Database | Purpose |
|---|---|
| `C:/Data/CUBS/CUBS.FDB` | development |
| `C:/Data/CUBS/CUBS_TEST.FDB` | integration tests - **tests write here, never to development** |

Default credentials in `application.yml`; override them without editing the file:

```powershell
$env:CUBS_DB_USER     = "SYSDBA"
$env:CUBS_DB_PASSWORD = "your-password"
```

Flyway owns the schema. `V1__schema.sql` (23 tables) and `V2__seed.sql` are already applied and
must not be edited - `validate-on-migrate: true` fails the build if a checksum changes. New work
ships as `V3__...`, `V4__...`.

## Build and run

```powershell
cd cubs
.\mvnw.cmd clean test        # 223 tests, writes screenshots to target/ui
.\mvnw.cmd javafx:run        # launch the desktop app
```

From NetBeans: **File -> Open Project**, select this folder, set the project JDK to 21, run
`com.cubs.CubsLauncher`.

## Packaging

```powershell
.\package.ps1              # dist/CUBS-0.1.0.exe  - WiX installer, per-user, no admin
.\package.ps1 -ImageOnly   # dist/CUBS/CUBS.exe    - plain folder, no WiX needed
```

`package.ps1` is unsigned, so a session may need
`Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass` first.

WiX Toolset 3.x is needed only for the installer, and it does **not** have to be installed.
One-time download of the portable binaries (no admin, no UAC):

```powershell
Invoke-WebRequest 'https://github.com/wixtoolset/wix3/releases/download/wix3141rtm/wix314-binaries.zip' -OutFile "$env:TEMP\wix314-binaries.zip"
Expand-Archive "$env:TEMP\wix314-binaries.zip" -DestinationPath "$env:LOCALAPPDATA\cubs-tools\wix314"
```

Notes:

- JDK 21 supports **WiX 3.x only** - v4/v5 need JDK 24+.
- **Build into `dist/`, not `target/`.** jpackage marks its launchers read-only, so building
  under `target/` makes `mvn clean` fail with "Failed to delete ... CUBS.exe".
- Sizes: app-image 204 MB, compressed installer 104 MB. M6 reduces both with a `jlink` runtime.
- **Do not run the installer from inside the DSH workspace tree**: its entry denies deleting
  child files, which the WiX bootstrapper needs. `package.ps1` copies it to
  `%LOCALAPPDATA%\CUBS-build\` and prints that path.

## Project layout

```
src/main/java/com/cubs
  CubsLauncher.java          plain main (packaging-safe: does not extend Application)
  CubsApplication.java       JavaFX + Spring lifecycle
  CubsSpringBootApp.java     Spring configuration root
  core/
    config/                  Clock
    diagnostics/             schema health probe
    error/                   ErrorCode + Errors + CubsException
    security/                ModuleCode, AccessRight, SignedInUser, SessionContext
    ui/                      FxmlLoader, SceneRouter, ShellView, Formats, Dialogs, AppInfo
  iam/
    auth/                    CUBS_01 sign-in, password policy, lockout, first-run admin
    user/                    CUBS_07 user management
    access/                  CUBS_11 permission resolution and the matrix
    audit/                   CUBS_12 audit trail
  shell/                     application frame
  dashboard/                 landing page
src/main/resources
  fxml/                      one FXML document per screen
  css/                       tokens -> base -> components -> screens
  db/migration/              Flyway V1, V2 (do not edit)
  messages.properties        every literal string from the specification
```

Feature packages are created as each use case is implemented, one package per use case, holding
its entity, repository, service, controller and FXML.

## Design

The UI follows direction **A - Cobalt Ledger** from the approved Figma file. Colours are defined
once, in `css/tokens.css`; no screen hard-codes a hex value.

| Token | Value | Role |
|---|---|---|
| `-cubs-primary` | `#1E46B3` | primary action, money figures |
| `-cubs-sidebar` | `#1E43A9` | sidebar surface |
| `-cubs-primary-hover` | `#1E3C8F` | hover / deep |
| `-cubs-purple` | `#681EA9` | in-between document state (Transferred) |
| `-cubs-success` | `#147B4B` | Paid, Active |
| `-cubs-canvas` | `#F8FAFC` | page canvas |
| `-cubs-ink` / `-cubs-muted` | `#0F172A` / `#64748B` | text |
| `-cubs-border` | `#E2E8F0` | borders |

Type is Inter; **Inter is not installed on the development machine**, so rendering currently
falls back to Segoe UI. Bundling the font is an open item.

Two JavaFX CSS traps worth knowing, both of which cost time here:

- **FXML does not split a space-separated `styleClass`.** `styleClass="button-primary block"`
  matches neither class. Use one class per control.
- A **byte-order mark anywhere in a CSS file** stops JavaFX parsing from that point on, silently.

## Documentation

| File | Contents |
|---|---|
| `docs/adr/0001-database-firebird.md` | why Firebird rather than MariaDB |
| `docs/adr/0002-packaging.md` | jpackage findings, WiX, and the failing-drive diagnosis |
| `docs/schema/deviations.md` | every accepted departure from the spec or ERD, with its migration; Firebird gotchas, interpretation decisions |
| `docs/traceability.md` | use case -> package -> design frame -> test |
| `docs/operator-guide.md` | install, backup, restore, customer codes and troubleshooting for the person running it |
| `docs/ERD-CUBS-Page-3.jpg` | the ERD this schema implements |

## Installing on Windows

The installer is **not code-signed**. There is no certificate for this project, so Windows
SmartScreen will show "Windows protected your PC" on first run. Choose **More info → Run anyway**.
The publisher is not verified, and that warning is accurate: it reflects a missing certificate,
not a corrupted file.

To check the download instead of trusting the dialog, every release publishes `SHA256SUMS.txt`
beside the installer:

    certutil -hashfile CUBS-<version>.exe SHA256

Compare the result with the line in `SHA256SUMS.txt`. Signing would remove the warning entirely;
it needs a code-signing certificate, which is a purchase rather than a code change.
