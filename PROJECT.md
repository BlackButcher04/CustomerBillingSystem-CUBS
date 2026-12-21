# PROJECT — CUBS Billing System

## Overview
CUBS Billing System is a desktop billing application for quotations, cash sales, payments
(knock-offs), sales history, reporting, master data, user access and audit trail. All fourteen
use cases in the supplied Use Case Spec are implemented. This file is the living project plan
and progress reference required by Rule 0.

## Source documents
- Use Case Spec (`Use Case Spec.docx`) — referenced by `docs/traceability.md`; the file itself is
  not present in this working tree. Its use case → code → test mapping lives in
  `docs/traceability.md`.
- ERD image — `docs/ERD-CUBS-Page-3.jpg`.
- Approved Figma file — `v3yyb7IsxMpyLmb5Vu9zc7` (frame IDs in `docs/traceability.md`).
- Accepted deviations — `docs/schema/deviations.md`.
- Schema history — `src/main/resources/db/migration/V1`–`V24` (see `docs/traceability.md`).

## Stack, environment and rules
- Java 21, Spring Boot 3.5, JavaFX 21 (FXML + controllers), Spring Data JPA, Flyway.
- Firebird 5; development database `C:/Data/CUBS/CUBS.FDB`, test database
  `C:/Data/CUBS/CUBS_TEST.FDB`. Connection is configured through `CUBS_DB_HOST`,
  `CUBS_DB_PORT`, `CUBS_DB_FILE` and related `application.yml` properties.
- PDF: OpenPDF (generation) and PDFBox (inspection/preview rasterising). Apache POI for Excel.
- Build: `.\mvnw.cmd clean test`, `.\mvnw.cmd javafx:run`, packaging via `.\package.ps1`.
- Flyway history is append-only: never edit V1/V2 (or any applied migration); add a new
  migration. Tests against `CUBS_TEST.FDB` clean up the rows they create.
- User/agent rules: read `PROJECT.md` first, plan before mutation and wait for approval; update
  this file in the same change as every workspace file creation/modification/deletion.

## Architecture and data
- Layered Spring application under `src/main/java/com/cubs`, grouped by domain:
  `iam`, `masterdata`, `sales`, `reporting`, `core`, `backup`.
- JavaFX UI under `src/main/resources/fxml` with controllers in the matching domain packages;
  `SceneRouter` maps `ModuleCode` values to views; `ShellController` owns navigation and the
  sidebar.
- Sales documents (`Quotation`, `CashSale`) extend `SalesDocument` with `DocumentLineItem`;
  customer name/address/attention are snapshotted at issue time. Payments settle bills through
  `PaymentKnockoff` and never exceed the bill's outstanding amount; cancellation keeps rows and
  sets `CANCELLED`.
- Reporting: `ReportTemplate`/`ReportField` drive column selection and order; stored template
  settings still apply grouping and sorting to report data. The Customize Report form itself
  exposes fields, paper size and footer only, preserving a template's stored header and order
  settings when it is saved. `DocumentPrintService` builds PDFs through either `SimpleLayoutRenderer` (four simple trade
  layouts) or the older template-driven renderer. The Simple A4 quotation and cash sale reserve
  at least twenty item rows and print the template footer as the closing message (B) or terms
  (D) between the total and signature; the layout style is saved per template in
  `report_template_setting`. `DocumentPrinter` rasterises pages and owns the in-app print
  preview/dialog. `CustomizeReportController` edits templates and previews them.
- Schema is the ERD plus accepted deviations; V18 retired obsolete standard layouts. Current
  source version is **0.9.61** (pom.xml), matching the newest release tag `v0.9.61`.
- Reports and lists use the same `TableFilters` column-header filtering pattern; Sales History
  exports to Excel and PDF.

## Milestones
- **M1 — core domains and all 14 use cases implemented** — done (0.9.x). Traceability maps every
  use case to package, design frame and tests.
- **M2 — simple trade layouts and in-app printing/preview** — done through 0.9.50. Four simple
  layouts (quotation A4, cash sale A4, cash sale half A5 landscape, official receipt), format
  dialog, raster print, in-app preview with zoom.
- **M3 — customer code format and list refinements** — done (0.9.60, V19–V23).
- **M4 — Customize Report preview uses the selected layout and sample data** — done; released in
  0.9.61 (21 Dec 2026).
- **M5 — pending operational items** — email credentials, audit retention purge, installer
  signing, embedded Firebird, import path, external integration (see Known issues).
- **M6 — Simple A4 layouts match the SQL Accounting trade form** — done; released in 0.9.61
  (22 Dec 2026). The two Simple A4
  layouts reserve twenty item rows; the template footer prints as B on quotations and D on cash
  sales, edited as a multi-line field on Customize Report; V24 seeds the defaults. The two
  quotation signature lines now sit on one row, each half its former length, and the quotation
  terms sit below the total with no long rule between them and the closing message.

## Progress log

| Date | Change | Files | Verification | Notes |
|---|---|---|---|---|
| 2026-12-21 | Customize Report Preview now renders the layout selected in the format picker with sample data: receipt detail extraction refactor, new `previewTemplate`/`renderSample` with dummy quotation, cash sale, receipt and sales-history data, removed old most-recent-record preview | `src/main/java/com/cubs/reporting/print/DocumentPrintService.java` | `DocumentPrintTest` 14/14; full suite 226/226 | Works with an empty database; only Company Profile is read. |
| 2026-12-21 | Preview button uses the selected template and opens the app's own `DocumentPrinter` preview window instead of opening the PDF in the OS viewer | `src/main/java/com/cubs/reporting/template/ui/CustomizeReportController.java` | `UiSmokeTest` 40/40; full suite 226/226 | Same window/zoom as Sales screen previews. |
| 2026-12-21 | Added tests for every simple/template preview, the half-page layout, and the Customize Report Preview button | `src/test/java/com/cubs/reporting/DocumentPrintTest.java`, `src/test/java/com/cubs/UiSmokeTest.java` | full suite 226/226, 0 failures/errors | Half-page test accounts for PDF `/Rotate 90`. |
| 2026-12-21 | Refreshed traceability counts and recorded the preview behaviour | `docs/traceability.md` | doc review | 226 tests; UiSmokeTest 40; DocumentPrintTest 14. |
| 2026-12-21 | Created the project living plan and progress reference | `PROJECT.md` | doc review | Seeded from README, traceability and current implementation state. |
| 2026-12-22 | Moved the Customer code format entry from the Customers toolbar to Tools → Customer Code; Tools navigation is built per section, the entry appears only with Customer edit rights, and the router starts the settings page | `src/main/java/com/cubs/shell/ShellController.java`, `src/main/java/com/cubs/core/ui/SceneRouter.java`, `src/main/java/com/cubs/masterdata/customer/ui/CustomerListController.java`, `src/main/resources/fxml/customers.fxml`, `src/main/resources/fxml/customer-code-format.fxml`, `src/main/java/com/cubs/masterdata/customer/ui/CustomerCodeFormatController.java`, `src/test/java/com/cubs/UiSmokeTest.java` | `UiSmokeTest` 41/41; full suite 227/227, 0 failures/errors | No new ModuleCode or DB migration; Save and Back still return to Customers. Docs updated: `docs/traceability.md`, `docs/operator-guide.md`, `docs/schema/deviations.md`. |
| 2026-12-22 | Simple A4 quotation and cash sale layouts now reserve at least twenty item rows for handwriting; the template footer prints as the quotation closing message (B) or cash-sale terms (D) between the totals and signature; the footer is edited as a multi-line field, the Simple renderer style survives Save as new template and rename, and V24 seeds the default B/D text | `src/main/java/com/cubs/reporting/print/SimpleLayoutRenderer.java`, `src/main/java/com/cubs/reporting/print/DocumentPrintService.java`, `src/main/java/com/cubs/reporting/template/ReportTemplateService.java`, `src/main/java/com/cubs/reporting/ReportTemplateSetting.java`, `src/main/java/com/cubs/reporting/template/ui/CustomizeReportController.java`, `src/main/resources/fxml/customize-report.fxml`, `src/main/resources/db/migration/V24__simple_layout_footer.sql`, `src/test/java/com/cubs/reporting/print/SimpleLayoutRendererTest.java`, `src/test/java/com/cubs/reporting/DocumentPrintTest.java`, `src/test/java/com/cubs/reporting/ReportTemplateTest.java`, docs | `DocumentPrintTest`, `ReportTemplateTest`, `SimpleLayoutRendererTest` pass; full suite 236/236, 0 failures/errors; one-page sample PDFs inspected | Working tree only; no commit or version bump. Backup `.backup/sql-a4-20261222-004043`. System layouts stay read-only; use Save as new template. |
| 2026-12-22 | The Simple A4 quotation's two signature rules now share one row; the closing notes occupy a separate table row above the signatures so a wrapped note on either side no longer pushes its rule down | `src/main/java/com/cubs/reporting/print/SimpleLayoutRenderer.java`, `src/test/java/com/cubs/reporting/DocumentPrintTest.java`, docs | `DocumentPrintTest` 18/18; full suite 237/237, 0 failures/errors; regenerated quotation sample inspected | Working tree only; no commit or version bump. Backup `.backup/quotation-signature-20261222-005704`. |
| 2026-12-22 | Each Simple A4 quotation signature rule is now half its previous length; the two rules still share one row with a clear gap between them, while cash-sale and receipt signature rules are unchanged | `src/main/java/com/cubs/reporting/print/SimpleLayoutRenderer.java`, `src/main/java/com/cubs/reporting/print/DocumentPrintService.java`, `src/test/java/com/cubs/reporting/DocumentPrintTest.java`, docs | `DocumentPrintTest` 19/19; full suite 238/238, 0 failures/errors; regenerated quotation sample inspected | Working tree only; no commit or version bump. Backup `.backup/quotation-signature-half-20261222-010406`. |
| 2026-12-22 | The Simple A4 quotation now prints its terms on the row below the total and omits the long rule between the terms and the closing message; the total keeps its own row and right-hand box, while the cash-sale and receipt totals keep their existing borders | `src/main/java/com/cubs/reporting/print/SimpleLayoutRenderer.java`, `src/test/java/com/cubs/reporting/DocumentPrintTest.java`, docs | `DocumentPrintTest` 20/20; full suite 239/239, 0 failures/errors; regenerated quotation sample inspected | Working tree only; no commit or version bump. Backup `.backup/quotation-terms-20261222-011148`. |
| 2026-12-22 | Removed the Order section (Group by, Sort by, Direction) from the Customize Report form; saving or copying a layout preserves its stored grouping, sorting field and direction unchanged | `src/main/resources/fxml/customize-report.fxml`, `src/main/java/com/cubs/reporting/template/ui/CustomizeReportController.java`, `src/test/java/com/cubs/UiSmokeTest.java`, docs | `UiSmokeTest` 41/41; full suite 239/239, 0 failures/errors | Working tree only; no commit or version bump. Backup `.backup/customize-report-order-20261222-011928`. |
| 2026-12-22 | Removed the Header label and text field from the Customize Report form; saving or copying a layout preserves its stored header text | `src/main/resources/fxml/customize-report.fxml`, `src/main/java/com/cubs/reporting/template/ui/CustomizeReportController.java`, `src/test/java/com/cubs/UiSmokeTest.java`, docs | `UiSmokeTest` 41/41; full suite 239/239, 0 failures/errors | Working tree only; no commit or version bump. Backup `.backup/customize-report-header-20261222-012448`. |
| 2026-12-22 | Cut release 0.9.61: bumped the source and packaging version; refreshed README, HANDOVER and traceability for all fourteen use cases; the release includes the Customize Report previews, SQL-style A4 layouts (V24), Customer Code in Tools and the removal of the order and header controls | `pom.xml`, `src/main/java/com/cubs/core/ui/AppInfo.java`, `package.ps1`, `README.md`, `docs/HANDOVER.md`, `docs/traceability.md`, `PROJECT.md` | full suite 239/239, 0 failures/errors; installer and app-image guards passed; portable zip built; GitHub release v0.9.61 assets verified against local SHA-256 digests | Committed, tagged and pushed as v0.9.61. |

## Decisions and open questions
- **Preview uses sample data, not the most recent record.** It must work with an empty database
  and prove the selected layout, including all four simple trade layouts. Company Profile is the
  only database read for the letterhead.
- **Preview goes through `DocumentPrinter`**, not `Desktop.open`, so it is the same in-app
  zoomable window used by Sales screens and leaves no stray temp files.
- **Simple layout selection is saved with the template.** New and copied templates store
  `layoutStyle` (`SIMPLE` or `FIELDS`) as a `report_template_setting` key, so a Simple layout
  keeps its renderer after Save as new template and rename; older templates without the setting
  fall back to the `simple...` name prefix, and the half-page variant is chosen by A5 paper size.
- **B and D are template footer text.** On the Simple A4 quotation and cash sale,
  `report_template.footer_text` prints between the totals and the signature. It is edited as a
  multi-line footer on Customize Report; system layouts stay read-only, so copy one with Save as
  new template. V24 seeds the default text using the company name at migration time; a later
  company-profile rename does not rewrite saved footer text.
- **The Simple A4 quotation has its own terms layout.** Its terms sit below the total, and no
  rule separates them from the closing message B. Cash-sale terms and the receipt keep their
  existing rows and borders; the renderer's `quotationLayout` flag keeps these differences
  quotation-only.
- **Customize Report no longer shows grouping or sorting controls.** The stored `groupField`,
  `sortField` and `sortDirection` values are still read and written unchanged when a layout is
  saved or copied, so existing layouts and their report ordering keep working.
- **Customize Report no longer shows a header text field.** The stored `header_text` is still
  loaded and written unchanged when a layout is saved or copied, so templates that already print
  a header keep it; the Simple trade layouts do not print template header text.
- **Customer Code is a Tools shortcut, not a new access-control module.** It stays gated by the
  Customer edit right, so no new ModuleCode, permission row or migration is needed.
## Known issues
- Outstanding operational items from `docs/traceability.md`: e-mail delivery lacks SMTP
  credentials; audit retention purge is not implemented; installer is unsigned; embedded Firebird
  is scoped but not built; no data import path; no external integration surface; five usability
  findings remain open.
- `docs/usability-evaluation.md` was evaluated at 0.9.2 and does not cover later screens.
- The default D footer seeded by V24 contains the company name as it was at migration time; after
  a company-profile rename, edit the footer on a custom copy.
