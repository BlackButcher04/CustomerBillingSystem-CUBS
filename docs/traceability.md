# Traceability — use case → code → screen → test

Every use case in `Use Case Spec.docx` maps to one package, design frames, and a test that
proves it. Frame IDs are from the approved Figma file `v3yyb7IsxMpyLmb5Vu9zc7`
(recorded in `design-change-log.md`).

Status: **all fourteen use cases are implemented and covered by the suite.** Version 0.7.3.
The suite totals 161 tests; the counts below are per class.

| Use case | Package | Design frames | Tests | Status |
|---|---|---|---|---|
| CUBS_01 Login User | `iam.auth` | `2:35`, `2:60`, `10:923`, `2:116` | `AuthServiceTest` (12), `PasswordPolicyTest` (6), `FirstRunServiceTest` (5) | **done** |
| CUBS_02 Manage Customer | `masterdata.customer` | `2:150`, `6:218` | `MasterDataServiceTest` (15) | **done** |
| CUBS_03 Open Quotation | `sales.quotation` | `2:593`, `6:370`, `7:264` | `SalesDocumentTest` (25) | **done** |
| CUBS_04 Open Cash Sales | `sales.cashsale` | `2:789`, `6:534` | `SalesDocumentTest` (25) | **done** |
| CUBS_05 Knockoff Payment | `sales.payment` | `2:962`, `7:600` | `PaymentTest` (12) | **done** |
| CUBS_06 View Sales History | `reporting.history` | `6:698`, `7:701` | `SalesHistoryTest` (6) | **done** — Excel and PDF export |
| CUBS_07 Manage User | `iam.user` | `9:363`, `9:542`, `9:646` | `UiSmokeTest.rendersUsers`, `rendersUserForm` | **done** |
| CUBS_08 Manage Payment Type | `masterdata.paymenttype` | `9:663` | `MasterDataServiceTest` (15) | **done** |
| CUBS_09 Manage Document Number | `masterdata.documentnumber` | `9:817` | `DocumentNumberFormatTest` (8), `NumberGeneratorTest` (8) | **done** |
| CUBS_10 Manage Company Profile | `masterdata.companyprofile` | `9:973` | `MasterDataServiceTest` (15) | **done** |
| CUBS_11 Manage User Access Control | `iam.access` | `9:1072` | `AccessControlServiceTest` (7) | **done** — one reading open, see deviations |
| CUBS_12 View Audit Trail | `iam.audit` | `9:1272` | `UiSmokeTest.rendersAuditTrail` | **done** — Excel and PDF export |
| CUBS_13 Transfer Quotation | `sales.transfer` | `7:431` | `SalesDocumentTest.transferRecordsTheLinkBothWays` | **done** — link recorded in V7 |
| CUBS_14 Customize Report | `reporting.template` | `9:1718` | `ReportTemplateTest` (11), `DocumentPrintTest` (5) | **done** — preview, print, PDF, grouping and sorting |

## Screens delivered

Every list screen has a form on its own page, which is how the design frames draw them.

| Screen | FXML | Test | Screenshot |
|---|---|---|---|
| First-run administrator setup | `first-run.fxml` | `rendersFirstRun` | `target/ui/first-run.png` |
| Sign in (CUBS_01) | `login.fxml` | `rendersLogin` | `target/ui/login.png` |
| Set a new password (CUBS_01 A-1) | `change-password.fxml` | `rendersChangePassword` | `target/ui/change-password.png` |
| Application shell, nav filtered by rights | `shell.fxml` | `rendersShell` | `target/ui/shell.png` |
| Dashboard | `dashboard.fxml` | `rendersDashboard` | `target/ui/dashboard.png` |
| Customers list (CUBS_02) | `customers.fxml` | `rendersCustomers` | `target/ui/customers.png` |
| Customer form (CUBS_02) | `customer-form.fxml` | `rendersCustomerForm` | `target/ui/customer-form.png` |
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

## Capabilities added beyond the specification

These are not use cases in `Use Case Spec.docx`. Each has a record in
`docs/schema/deviations.md`.

| Capability | Version | Note |
|---|---|---|
| Backup and restore with gbak | 0.7.0 | Before sign-in, at the owner's decision |
| Customer snapshot on documents (V3, V4) | 0.6.5 | A document keeps the name it was issued under |
| Customer phone optional (V5) | 0.6.9 | The name is the only compulsory field |
| Discount lines (V6) | 0.6.10 | A negative unit price; totals stay non-negative |
| Transfer provenance (V7) | 0.6.12 | A quotation names its bills and a bill its quotation |

## Still outstanding

- **Audit retention purge.** `AuditQueryService.expiredBefore()` can compute what is older than
  twelve months, but nothing deletes it: destroying audit data should be an explicit decision.
- **E-mail delivery of credentials.** Implemented and wired, but no SMTP account has been supplied,
  so it writes to the log. The reset dialog always shows the temporary password as well.
- **The CUBS_11 E-1 reading** is still recorded as awaiting the owner's confirmation in
  `docs/schema/deviations.md`.
- **A full restore has never been run against a live database.** The staging and swap are tested;
  the complete gbak restore is not.

## Build guard

`package.ps1` now verifies the **trimmed** runtime before reporting success: a
`--self-test` mode in `CubsLauncher` loads every class the application needs, then the
build launches the app and requires a window titled `CUBS`. This exists because release 0.7.1
shipped a runtime missing `java.scripting` and could not start, while every test passed on
the development JDK.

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
