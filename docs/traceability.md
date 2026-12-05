# Traceability — use case → code → screen → test

Every use case in `Use Case Spec.docx` maps to one package, design frames, and a test that
proves it. Frame IDs are from the approved Figma file `v3yyb7IsxMpyLmb5Vu9zc7`
(recorded in `design-change-log.md`).

Status: **M1 complete.** Four use cases are implemented and verified.

| Use case | Package | Design frames | Tests | Status |
|---|---|---|---|---|
| CUBS_01 Login User | `iam.auth` | `2:35`, `2:60`, `10:923`, `2:116` | `AuthServiceTest` (12), `PasswordPolicyTest` (6) | **done** |
| CUBS_02 Manage Customer | `masterdata.customer` | `2:150`, `6:218` | — | not started |
| CUBS_03 Open Quotation | `sales.quotation` | `2:593`, `6:370`, `7:264` | — | not started |
| CUBS_04 Open Cash Sales | `sales.cashsale` | `2:789`, `6:534` | — | not started |
| CUBS_05 Knockoff Payment | `sales.payment` | `2:962`, `7:600` | — | not started |
| CUBS_06 View Sales History | `sales.history` | `6:698`, `7:701` | — | not started |
| CUBS_07 Manage User | `iam.user` | `9:363`, `9:542`, `9:646` | `UiSmokeTest.rendersUsers` | **done** |
| CUBS_08 Manage Payment Type | `masterdata.paymenttype` | `9:663` | — | not started |
| CUBS_09 Manage Document Number | `masterdata.documentnumber` | `9:817` | — | not started |
| CUBS_10 Manage Company Profile | `masterdata.companyprofile` | `9:973` | — | not started |
| CUBS_11 Manage User Access Control | `iam.access` | `9:1072` | `AccessControlServiceTest` (7) | **done** |
| CUBS_12 View Audit Trail | `iam.audit` | `9:1272` | `UiSmokeTest.rendersAuditTrail` | **done except export** |
| CUBS_13 Transfer Quotation | `sales.transfer` | `7:431` | — | not started |
| CUBS_14 Customize Report | `reporting` | `9:1718` | — | not started |

## Screens delivered

| Screen | FXML | Test | Screenshot |
|---|---|---|---|
| First-run administrator setup | `first-run.fxml` | `rendersFirstRun` | `target/ui/first-run.png` |
| Sign in (CUBS_01) | `login.fxml` | `rendersLogin` | `target/ui/login.png` |
| Set a new password (CUBS_01 A-1) | `change-password.fxml` | `rendersChangePassword` | `target/ui/change-password.png` |
| Application shell, nav filtered by rights | `shell.fxml` | `rendersShell` | `target/ui/shell.png` |
| Dashboard | `dashboard.fxml` | `rendersDashboard` | `target/ui/dashboard.png` |
| Users, master and detail (CUBS_07) | `users.fxml` | `rendersUsers` | `target/ui/users.png` |
| Access Control, two matrices (CUBS_11) | `access-control.fxml` | `rendersAccessControl` | `target/ui/access-control.png` |
| Audit Trail, filtered (CUBS_12) | `audit-trail.fxml` | `rendersAuditTrail` | `target/ui/audit-trail.png` |
| Module placeholder | `placeholder.fxml` | `rendersPlaceholder` | `target/ui/placeholder.png` |

## Explicitly deferred

- **Excel and PDF export** from Sales History (CUBS_06 A-1) and Audit Trail (CUBS_12 A-1).
  Both need the same library decision, so they are built together once in M5 rather than twice.
  The Audit Trail's Download button is present and says so when pressed.
- **E-mail delivery of credentials** (CUBS_01 A-1, CUBS_07 A-2). No SMTP account has been
  supplied; `CredentialDelivery` logs instead, and the reset dialog shows the temporary password
  so the administrator can pass it on.
- **Audit retention purge.** `AuditQueryService.expiredBefore()` can compute what is older than
  twelve months, but nothing deletes it: destroying audit data should be an explicit decision.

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
