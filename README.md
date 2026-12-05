# CUBS - Customer Billing System

A desktop billing system for a single company: quotations, cash sales, quotation transfer,
knockoff payments, sales history, reporting and print, with role-based access control and a
12-month audit trail.

**Java 21 | JavaFX 21 | Spring Boot 3.5 | Firebird 5**

> This README is deliberately ASCII-only. An earlier edit round-tripped through a tool that
> decoded UTF-8 as Windows-1252 and turned every em dash into mojibake; plain ASCII removes
> that failure mode from the file most likely to be opened in a random editor.

## Status

**M1 complete.** The four identity and access use cases are implemented, tested and reachable
from the running application.

Working today:

- **CUBS_01 sign-in** - split-screen sign in, empty-field and invalid-credential handling, five
  failed attempts locking the account for fifteen minutes, forced password change for temporary
  passwords, and sign-out recorded in the audit trail
- **CUBS_07 users** - list with search and role/status filters, an account form, deactivate,
  and a password reset that displays the generated temporary password
- **CUBS_11 access control** - role matrix and per-user overrides, clamped so a user can never
  exceed their role, with the administrator floor on Access Control and Audit Trail
- **CUBS_12 audit trail** - filtered, read-only record of every sign-in, failure, password
  change, account change and access-control change
- role-based navigation: the sidebar is generated from `ModuleCode` and filtered by the View
  right loaded at sign-in, so a module a user cannot see is not offered
- BCrypt password hashing (work factor 12) and a password policy of 8+ characters with
  uppercase, lowercase and digit
- 44 automated tests, all green

Not yet: the sales use cases (M2 onwards) and Excel/PDF export.

The first administrator is created automatically on an empty database:

```
username: admin
password: Admin@123      (must be changed at first sign-in)
```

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
.\mvnw.cmd clean test        # 44 tests, writes screenshots to target/ui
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
| `docs/schema/deviations.md` | the 8 ERD deviations, Firebird gotchas, interpretation decisions |
| `docs/traceability.md` | use case -> package -> design frame -> test |
| `docs/ERD-CUBS-Page-3.jpg` | the ERD this schema implements |
