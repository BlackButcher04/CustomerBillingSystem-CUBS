# CUBS — Customer Billing System

A modern Java desktop billing application built with **JavaFX 21**, **Spring Boot 3.5** and **Firebird 5**.

## Current status

**Phase 1 — security foundation.** The project opens in NetBeans, connects to Firebird, runs Flyway migrations, and now includes:

- Split-screen sign-in
- Forced password change for temporary passwords
- Five-attempt / 15-minute account lockout
- Role and per-module permissions loaded at sign-in
- Main shell with role-aware navigation
- Dashboard with live counts from Firebird
- Audit entries for sign-in, sign-out and password changes

The master-data screens (customers, users, payment types, company profile, document numbering, access control) are Phase 2.

## Requirements

| Tool | Version |
|---|---|
| JDK | 21 (installed) |
| NetBeans | Java 21-compatible |
| Firebird | 5.0.4, server mode |
| Maven | 3.9+ (NetBeans bundled Maven is fine) |

The Firebird database already created on this machine:

```
C:\Data\CUBS\CUBS.FDB       development
C:\Data\CUBS\CUBS_TEST.FDB  integration tests
```

Default development credentials used by `application.yml`:

```
user:     SYSDBA
password: masterkey
```

Override them without editing the file:

```powershell
$env:CUBS_DB_USER = "SYSDBA"
$env:CUBS_DB_PASSWORD = "your-password"
```

## Open in NetBeans

1. **File → Open Project**
2. Select `F:\Project\Billing System\cubs`
3. Wait for Maven to resolve dependencies.
4. Set the project JDK to **21** if NetBeans has not done so.
5. Run the project. The main class is:

```
com.cubs.Launcher
```

The JavaFX window opens beside NetBeans. While it runs you can use:

- **Window → Debugging** for breakpoints and variables
- **Window → Output → CUBS** for console logs
- **Services → Databases** with the Jaybird driver to browse Firebird
- `logs/cubs.log` for the file log

## Command line

```powershell
# from the cubs folder, using NetBeans' Maven or a local Maven install
mvn clean test
mvn javafx:run
```

## Migrations

| File | Purpose |
|---|---|
| `V1__schema.sql` | Full Firebird schema: users, access control, audit, customers, company profile, document numbering, quotations, cash sales, transfers, payments, report templates, print snapshots |
| `V2__seed.sql` | Role rights, company profile, payment types, document-number formats, four system report templates |

The first administrator is created by `DataInitializer` on first start:

```
username: admin
password: Admin@123
```

The account is flagged `must_change_password`, so the first successful sign-in opens the
**Set a new password** screen. Pick a password with at least 8 characters, one uppercase
letter, one lowercase letter and one digit. The dashboard opens after the change.

Sign-in has a lockout: after five wrong passwords the account is locked for 15 minutes.
Administrators can reset a user's password from the Users screen once Phase 2 is built.

## Project layout

```
src/main/java/com/cubs
  Launcher.java              NetBeans run/debug entry point
  CubApplication.java        JavaFX + Spring bootstrap
  CubsSpringBootApp.java     Spring configuration root
  config/                    security, seed data
  domain/                    JPA entities
  repository/                Spring Data repositories
  service/                   business and health services
  ui/                        FXML controllers
src/main/resources
  fxml/                      screens
  css/                       design tokens and application styles
  db/migration/              Flyway migrations
```

## Design

The UI follows the **Cobalt Ledger** direction from the Figma file: cobalt `#1E46B3`, deep cobalt `#1E3C8F`, success green `#147B4B`, purple `#681EA9`, on a `#F8FAFC` canvas. Tokens live in `tokens.css` so the green and purple themes can be added without touching layouts.
