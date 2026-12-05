# CUBS — Customer Billing System

A desktop billing system for a single company: quotations, cash sales, quotation transfer,
knockoff payments, sales history, reporting and print — with role-based access control and a
12-month audit trail.

**Java 21 · JavaFX 21 · Spring Boot 3.5 · Firebird 5**

## Status

**M0 — scaffold.** The application frame, the design tokens, the persistence wiring and the
packaging pipeline are in place. No use case is implemented yet: `0 of 14`.

What works today:

- split shell — brand sidebar, three navigation groups, 13 modules generated from `ModuleCode`
- design tokens from the approved Figma direction *A · Cobalt Ledger*
- Spring Boot + Hibernate + Hikari + Flyway wired to Firebird, with `ddl-auto: none`
- a dashboard that reports live schema health (engine version, table count, latest migration)
- 14 automated tests: context, schema, module-code drift, money formatting, and screenshots of
  every screen
- a working `jpackage` app-image that launches and connects to the database

Milestones M1–M6 implement the 14 use cases. `docs/traceability.md` tracks them.

## Requirements

| Tool | Version used |
|---|---|
| JDK | 21.0.13 (`jpackage` and `jlink` are required for M6) |
| Firebird | 5.0.4, server mode |
| Maven | 3.9+ (or the bundled `mvnw`) |

Set `JAVA_HOME` to the JDK before building, so `jpackage` and `jlink` are on the path.

## Database

| Database | Purpose |
|---|---|
| `C:/Data/CUBS/CUBS.FDB` | development |
| `C:/Data/CUBS/CUBS_TEST.FDB` | integration tests — **tests write here, never to development** |

Default credentials in `application.yml`; override without editing the file:

```powershell
$env:CUBS_DB_USER     = "SYSDBA"
$env:CUBS_DB_PASSWORD = "your-password"
```

Flyway owns the schema. `V1__schema.sql` (23 tables) and `V2__seed.sql` are already applied and
must not be edited — `validate-on-migrate: true` fails the build if a checksum changes. New
work ships as `V3__…`, `V4__…`.

## Build and run

```powershell
cd cubs
.\mvnw.cmd clean test        # 14 tests, writes screenshots to target/ui
.\mvnw.cmd javafx:run        # launch the desktop app
```

From NetBeans: **File → Open Project**, select this folder, set the project JDK to 21, run
`com.cubs.CubsLauncher`.

## Packaging

```powershell
.\package.ps1              # dist/CUBS-0.1.0.exe  — WiX installer, per-user, no admin
.\package.ps1 -ImageOnly   # dist/CUBS/CUBS.exe    — plain folder, no WiX needed
```

WiX Toolset 3.x is needed only for the installer, and it does **not** have to be installed.
One-time download of the portable binaries (no admin, no UAC):

```powershell
Invoke-WebRequest 'https://github.com/wixtoolset/wix3/releases/download/wix3141rtm/wix314-binaries.zip' -OutFile "$env:TEMP\wix314-binaries.zip"
Expand-Archive "$env:TEMP\wix314-binaries.zip" -DestinationPath "$env:LOCALAPPDATA\cubs-tools\wix314"
```

`package.ps1` prepends that folder to `PATH` for its own process only, so nothing on the
machine is changed permanently.

Notes:

- JDK 21 supports **WiX 3.x only** — v4/v5 need JDK 24+.
- **Build into `dist/`, not `target/`.** jpackage marks its launchers read-only, so building
  under `target/` makes `mvn clean` fail with "Failed to delete … CUBS.exe". `dist/` and
  `build/` are gitignored.
- Sizes: app-image 204 MB, compressed installer 104 MB. M6 reduces both with a `jlink` runtime.
- ⛔ **Installing currently hangs on this machine** — Windows has a pending servicing reboot and
  MSI installs queue behind TrustedInstaller. Restart, then run the installer. Details and
  evidence in `docs/adr/0002-packaging.md`.

## Project layout

```
src/main/java/com/cubs
  CubsLauncher.java          plain main (packaging-safe: does not extend Application)
  CubsApplication.java       JavaFX + Spring lifecycle
  CubsSpringBootApp.java     Spring configuration root
  core/
    diagnostics/             schema health probe
    error/                   ErrorCode (spec message keys) + CubsException
    security/                ModuleCode (the 13 modules)
    ui/                      FxmlLoader, SceneRouter, ShellView, Formats, AppInfo
  shell/                     application frame
  dashboard/                 M0 dashboard
src/main/resources
  fxml/                      one FXML document per screen
  css/                       tokens.css → base.css → components.css
  db/migration/              Flyway V1, V2 (do not edit)
```

Feature packages (`masterdata/`, `sales/`, `iam/`, `reporting/`) are created as each use case
is implemented, one package per use case, holding its entity, repository, service, controller
and FXML.

## Design

The UI follows direction **A · Cobalt Ledger** from the approved Figma file. Colours are
defined once, in `css/tokens.css`; no screen hard-codes a hex value.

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
falls back to Segoe UI. Bundling the font with `Font.loadFont()` is an open item.

## Documentation

| File | Contents |
|---|---|
| `docs/adr/0001-database-firebird.md` | why Firebird rather than MariaDB |
| `docs/adr/0002-packaging.md` | jpackage findings, WiX blocker |
| `docs/schema/deviations.md` | the 8 ERD deviations, and two Firebird gotchas |
| `docs/traceability.md` | use case → package → design frame → test |
| `docs/ERD-CUBS-Page-3.jpg` | the ERD this schema implements |
