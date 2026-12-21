# Handover — read this first in a new session

This file exists so a new session (or a new developer) does not rebuild months of context by
archaeology. It states where the product stands, how to build and release it, what is open, and which
mistakes have already been paid for.

Workspace: `E:\Project\Billing System` · Remote: `BlackButcher04/CustomerBillingSystem-CUBS`

---

## 1. Where the product stands

| Item | Value |
|---|---|
| Version | **0.9.61** in source and released; report previews, SQL-style A4 layouts, Customer Code in Tools and the leaner Customize Report form are released |
| Tag | `v0.9.61` (latest), then `v0.9.60`, `v0.9.59` ... |
| Released | `v0.9.61` - sample-data report previews, SQL-style A4 quotation and cash-sale layouts with editable B/D footers, Customer Code in Tools, and the Customize Report form without order or header controls; `dist\` holds `CUBS-0.9.61.exe`, the portable zip and `SHA256SUMS.txt`; check the GitHub assets with `gh release view v0.9.61` |
| Built here | `dist\CUBS\CUBS.exe` (app-image 0.9.61), `dist\CUBS-0.9.61.exe`, `dist\CUBS-0.9.61-portable.zip` |
| Tests | **239**, all passing |

Fourteen use cases (CUBS_01–CUBS_14) are implemented. `docs/traceability.md` maps each to its
package, design frames, tests and screenshots.

### What the product does

Quotations → transfer → cash sales → payments (knock-off) → sales history, with users, access
control, audit trail, document numbering, customer codes, company profile, four printable
trade layouts and customizable report templates with sample-data previews. JavaFX desktop
application on Firebird 5.

---

## 2. Environment

| Thing | Where |
|---|---|
| JDK 21 | `C:\Program Files\Java\jdk-21.0.13.0.3` — set `JAVA_HOME`; `mvnw.cmd` and `package.ps1` need it |
| Firebird 5 | service on `localhost:3050`; binaries in `C:\Program Files\Firebird\Firebird_5_0` (`isql.exe`, `gbak.exe`) |
| Development database | `C:\Data\CUBS\CUBS.FDB`, user `SYSDBA`, password `masterkey` |
| Test database | `C:\Data\CUBS\CUBS_TEST.FDB` — the suite writes to this, not to the dev database |
| WiX 3.14 (portable) | `%LOCALAPPDATA%\cubs-tools\wix314` — `package.ps1` finds it there |
| Installer output | `%LOCALAPPDATA%\CUBS-build\CUBS-<version>.exe` (the workspace `dist/` copy cannot run — see traps) |
| GitHub CLI | `C:\Program Files\GitHub CLI\gh.exe`, account `BlackButcher04` |

Build output (`build/`, `dist/`, `target/`, `logs/`) is git-ignored and regenerated.

---

## 3. Build, verify and release

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.13.0.3'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
.\mvnw.cmd -B test                      # 239 tests
.\package.ps1 -Version 0.9.61           # app-image → exe, with guards
.\package.ps1 -Version 0.9.61 -ImageOnly  # app-image only, quick look
```

`package.ps1` refuses to report success unless **all** of these pass:

1. jlink builds the trimmed runtime
2. the app-image builds with the diagnose script inside
3. `--self-test` — 14 probes on the **trimmed** runtime (JavaFX, OpenPDF, PDFBox, POI, mail, Firebird, BCrypt, Spring, and four JDK modules)
4. the jar launches and a window titled `CUBS*` appears
5. **the app-image launches** and a window appears — this is what a customer actually runs

### Release ritual

1. Bump version in `pom.xml`, `AppInfo.java`, `package.ps1` (all three)
2. Commit, then `git tag -a vX.Y.Z -m "..."` — an untagged HEAD is not pushed here
3. `git push origin main --follow-tags`
4. Build the installer and the portable zip:

```powershell
Copy-Item 'dist\CUBS' 'build\portable\CUBS' -Recurse -Force
Copy-Item 'packaging\START-HERE.txt' 'build\portable\'
Compress-Archive -Path 'build\portable\CUBS','build\portable\START-HERE.txt' `
                 -DestinationPath 'dist\CUBS-<v>-portable.zip'
```

5. Install it, verify the version and that the window appears:

```powershell
Start-Process "$env:LOCALAPPDATA\CUBS-build\CUBS-<v>.exe" -ArgumentList '/quiet' -Wait
Select-String "$env:LOCALAPPDATA\CUBS\app\CUBS.cfg" -Pattern 'app-version'
```

6. Write `SHA256SUMS.txt` for both artifacts
7. `gh release create` — then **upload each asset separately, in its own command, with retries**, and
   verify the server-side digests before declaring success:

```powershell
for ($t=1; $t -le 3; $t++) { gh release upload vX file --clobber; if ($LASTEXITCODE -eq 0) { break } }
gh release view vX --json isDraft,assets    # digests must equal SHA256SUMS
```

Two releases went out as drafts holding only the checksum because a 110 MB upload timed out and the
success was assumed. Verify the assets, every time.

---

## 4. Open work, in the order I would do it

| # | Work | Why |
|---|---|---|
| 1 | **Embedded Firebird spike** — bundle `fbclient.dll`, `engine13.dll`, ICU, `fbintl.dll` (~42 MB) so a single PC needs no Firebird install; `CUBS_DB_MODE=embedded\|server` | It is scoped and refused only by one blocker: the backup path calls `gbak.exe`, which embedded has none of. Replace it with Jaybird's `FBBackupManager` first — that must happen either way |
| 2 | **Import path (CSV first)** | The largest functional gap against SQL Accounting. Every accounting sale is won or lost on getting existing data in |
| 3 | **REST surface** | There is no external integration at all; a POS link today would mean reading the database directly |
| 4 | **Installer signing** | Unsigned → SmartScreen warning on every first run. Needs a certificate the owner has not supplied |
| 5 | **Five usability findings** — two minor, three cosmetic; the evaluation itself was run at 0.9.2 and predates the newest screens | Each finding listed with screen and fix in `docs/usability-evaluation.md`; deliberately deferred until those screens are next touched. A re-run would cover the screens added since |
| 6 | **SMTP** | Wired but no account supplied, so it logs. The reset dialog also shows the temporary password |
| 7 | **Audit retention purge** | `AuditQueryService.expiredBefore()` computes it; nothing deletes. Deleting audit data should stay an explicit decision |
| 8 | **CUBS_11 E-1 reading** | Recorded as awaiting the owner's confirmation in `docs/schema/deviations.md` |

Decisions still with the owner: whether the four "Simple" layouts become the default print format;
whether to add a Letter paper size (the supplied samples are Letter half, 216×140 mm, while we print
A4 half, 210×148 mm); whether transferring a quotation should carry its printed terms to the bill.

---

## 5. Traps already paid for — do not repeat

**Code**

- **Never delete a widget that another method reads.** `owner()` read a removed `titleLabel` and every toolbar action silently died with an NPE.
- **A removed page-title label leaves the shell header blank** — controllers must hold the heading text themselves (`heading()` / `headingDetail()`).
- **The navigation guard can block Cancel.** On a new document, `onBack` must clear `setEditInProgress(null)` after the discard check.
- **Lazy loading across a transaction boundary**: `ReportTemplate.columns` threw `LazyInitializationException` when printing with a chosen format. Load inside the transaction and carry the **id**, not the entity.
- **A `@Transactional` test can mask a lazy-load defect** — the regression test uses `Propagation.NOT_SUPPORTED`.
- **A new NOT NULL column breaks tests that build entities directly.** `new Customer()` inserts bypass `CustomerService`, so the V21 `customer_code NOT NULL` failed 67 tests across four sales/reporting classes until their fixtures set a unique code. Grep `new X(` in `src/test` when adding a required column.

**Packaging**

- **jpackage generates a product identity per build unless you pin it.** Without `--win-upgrade-uuid`, two versions register beside each other in one folder; removing either breaks the other, and the launcher reports **"Failed to launch JVM"**. Fixed in 0.9.41 and proven in 0.9.45 (upgrade in place, one product).
- **Green tests on the full JDK say nothing about the trimmed runtime.** 0.7.1 shipped without `java.scripting` and could not start.
- **The installer must run from outside the workspace.** A DSH workspace carries a "deny delete children" entry; the WiX bootstrapper fails inside it. Use `%LOCALAPPDATA%\CUBS-build`.
- **A failed startup shows "Failed to launch JVM"**, which names nothing. The real error is in the database window (0.9.43+) or `cubs-diagnose.cmd`.

**PowerShell** (this has cost more time than anything else)

- `String.Replace` has **no 3-argument overload** — the 2-argument form, or a check first.
- Single-quoted strings do **not** expand `` `n `` — a literal backtick was written into a Java file and broke the build.
- `[System.IO.File]::WriteAllText($path, $null)` **truncates the file to zero bytes**. Guard before writing.
- `Get-ChildItem -Filter 'V1*.sql'` matches **V10 first**. Use exact filenames.
- **A regex cannot move a nested XML block** — it stops at the first inner close tag and cuts the block in half. Count tags instead.
- Watch the **right PID**: the jpackage launcher spawns the application as a child process, so polling the launcher reports "no window" while the app is running fine.

---

## 6. How this project wants to be worked

- **Plan before mutating.** Inspect, present the plan with the facts that drive it, wait for an explicit go-ahead. One plan, one approval.
- **Verify by looking.** Render the screen or the PDF and inspect it; do not claim success from a green test or a `grep`. Several defects — A5 printing portrait, a three-column table given six-column widths, notes printing a literal `\n` — passed every assertion.
- **Disclose deviations.** Any departure from the spec or ERD gets a record in `docs/schema/deviations.md` naming the migration that makes it.
- **Say what was not done.** Close every task with changed / verified / untouched / not done.
- **Do not silently change scope.** If a request implies more than it says, ask.
- **Never trust a stale document.** `docs/traceability.md` drifted once; when a release changes behaviour, refresh it in the same release.

---

## 7. Documents worth reading, in order

| Document | Use |
|---|---|
| `docs/traceability.md` | use case → code → screen → test; what exists and why |
| `docs/schema/deviations.md` | every accepted departure from the spec, with its migration |
| `docs/adr/0001-database-firebird.md` | why Firebird, and what it cost |
| `docs/adr/0002-packaging.md` | why jpackage/jlink and the trimmed-runtime trap |
| `docs/operator-guide.md` | how the person running it installs, backs up, restores |
| `docs/client-install.md` | preparing a customer PC from nothing |
| `docs/usability-evaluation.md` | every reachable screen against Nielsen's ten heuristics, with severities and status. **Evaluated at 0.9.2**, so screens added since (dashboard tiles, the Customer/Terms tabs, the database failure window) are not covered by it |
