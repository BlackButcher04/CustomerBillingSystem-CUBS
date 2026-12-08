# Usability evaluation — Nielsen's ten heuristics

**Date:** 9 December 2026
**Build evaluated:** CUBS 0.9.2 (screens rendered from `target/ui`)
**Method:** every screen the operator can reach was rendered and read against Nielsen's ten
usability heuristics. Findings were rated 1–4 for severity, then re-checked against the source
before being fixed. Where a finding turned out to be wrong, the correction is recorded rather than
quietly dropped.

This is a desktop JavaFX application, not a Figma file, so findings cite the screen and the
element rather than a design node. There is no node ID to cite.

## Severity scale

| Rating | Meaning |
|---|---|
| 4 — Catastrophe | Blocks the task or loses data; no way forward |
| 3 — Major | Significant effort or a wrong decision; a workaround exists |
| 2 — Minor | Slows the operator; noticed once pointed out |
| 1 — Cosmetic | Polish only |

## Findings

| # | Screen · element | Heuristic | Sev | Issue | Status |
|---|---|---|---|---|---|
| 1 | Audit Trail · filter toolbar | 4 Consistency | 3 | Six controls truncated to `Cl…` `Sea…` `…` `P…` `Prev…` `E…` | **Fixed 0.9.3** — filters and actions on separate rows |
| 2 | Sales History · filter toolbar | 4 Consistency | 3 | Same truncation | **Fixed 0.9.3** |
| 3 | Cash sale / Quotation · whole form | 1 Status, 6 Recognition | 3 | Saved document opens read-only; nothing says why | **Fixed 0.9.3** — view-only line, hidden in edit mode |
| 4 | Cash sale / Quotation · Cancel, Back | 3 Control, 5 Error prevention | 3 | Typed work discarded with no confirmation | **Fixed 0.9.3** — compares against the snapshot taken when displayed |
| 5 | Backup and restore · Restore card | 5 Error prevention | 3 | Destructive action styled as neutral, no visible warning | **Fixed 0.9.3** — red warning; typed confirmation already existed |
| 6 | Lists and knock-off grid · empty state | 10 Help, 6 Recognition | 2 | Raw `No content in table`; Sales History alone had proper copy | Fixed 0.9.4 |
| 7 | Customers · lede | 2 Real world | 2 | Said name and phone required; phone optional since V5 | **Fixed 0.9.3** |
| 8 | Dashboard · cards and lede | 1 Status | 2 | Called itself the M0 scaffold; claimed 1 of 14 use cases | **Fixed 0.9.3** |
| 9 | Company Profile · preview card | 4 Consistency | 2 | Rules heading landed inside the printed-header preview | **Fixed 0.9.3** |
| 10 | Customize Report · right pane | 4 Consistency | 2 | Headings read Rules then Actions, inverted against every other form | Fixed 0.9.4 |
| 11 | Lists · bottom-left buttons | 1 Status | 2 | Open / Deactivate disabled with nothing selected, no explanation | Fixed 0.9.4 — hint line |
| 12 | Access Control · Save | 4 Consistency | 2 | Save role rights detached from the matrix it submits | Open |
| 13 | Placeholder · body | 1 Status | 2 | Stale "CUBS_03 — not built yet" copy | **Withdrawn** — unreachable; harness artifact |
| 14 | Change password · form | 3 Control | 2 | No way back and no statement that the change is mandatory | Fixed 0.9.4 |
| 15 | Payment · Amount card | 1 Status | 2 | Showed `Selected outstanding RM 0.00` before a bill was ticked | Fixed 0.9.4 |
| 16 | Lists · right edge | 8 Minimalist | 1 | Spare filler column on four lists | Open |
| 17 | Cash sale / Quotation · page | 8 Minimalist, 7 Efficiency | 1 | Scrollbar appears although content nearly fits; entry strip below the fold | Open |
| 18 | Document forms · action rail | 8 Minimalist | 1 | Full-width stacked buttons make the rail taller than needed | Open |

## Clean heuristics

- **7 Flexibility and efficiency** — the POS prompt after saving a cash sale, generated document
  numbers, list filters and inline customer creation all shorten the common path. No findings.
- **9 Error recovery** — messages are written for the operator, for example *"Quantity must be a
  whole number greater than zero, on line 'Widget'."* The remaining gap is placement: errors are
  reported at the top of the page, never on the field itself.
- **Screens with no findings:** Login, First run, Shell, User form, Payment Type form, Document
  Number form, Transfer.

## Corrections made to this report

Two findings did not survive checking, and are withdrawn rather than fixed:

- **#13** — the placeholder screen is not reachable. Every `ModuleCode` has its own case in
  `SceneRouter.viewFor`, so nothing falls through to the default. The stale copy was the test
  harness rendering the FXML with a sample module.
- **#5 (part)** — Restore already required a **typed confirmation word** before running, which is
  stronger than the dialog first proposed. Only the missing on-screen warning was real.

## What this evaluation did not cover

- A live session with a real operator entering a document end to end
- Keyboard-only navigation and screen-reader behaviour
- Performance perception on a slow machine or a large table
- The two modal flows that open over a document (payment prompt, transfer)

Those need a person in front of the application, not a screenshot.
