# ADR 0001 — Database engine: Firebird 5.0

- **Status:** Accepted (supersedes the open question carried through the design phase)
- **Date:** 2026-12-05
- **Deciders:** project owner (engine choice), lead (recommendation)

## Context

CUBS is a single-company desktop billing system for Windows, delivered as a
self-contained installer. MariaDB 11.4 LTS and Firebird 5.0 were both installed and
running on the development machine, so the choice was open.

The requirement that decides it is the delivery one: the finished product must install on a
customer PC **without administrator rights and without a separate database installation**.

## Options considered

### Firebird 5.0

- Embeddable: the engine (`plugins/engine13.dll`, present on this machine) is loaded into the
  application's own process, so there is no service, no port and no service account.
- Redistributable client + engine + runtime ≈ **16 MB** — small enough to ship inside an installer.
- Licence **IPL 1.0 / IDPL**: permissive, imposes nothing on the application that ships with it.
- One `.FDB` file: backup is a copy, and a demo database can be handed over as one file.
- `gbak` gives a consistent online backup.
- Stable line is 5.0.x; 6.0 is Alpha (Q4 2026) with a final release scheduled Q4 2027.
- Costs: `hibernate-community-dialects` and `flyway-firebird` are extra dependencies, and the
  ecosystem is small compared with MariaDB.

### MariaDB 11.4 LTS

- **Not embeddable.** A self-contained installer means bundling a server, initialising a data
  directory on first run, managing a process, and choosing a port.
- ≈ **200 MB** trimmed (≈400 MB full).
- Licence **GPLv2** on the server: shipping it inside the product imposes GPL obligations on
  that distribution.
- Natively supported by Hibernate 6 and Flyway core — genuinely simpler wiring.
- Very large ecosystem, familiar to lecturers and examiners.
- Supported to 2029.

## Decision

**Firebird 5.0.**

MariaDB's advantages — ecosystem, familiarity, fewer Spring moving parts — are real but do not
outweigh the deployment requirement, which MariaDB cannot satisfy without a bundled server
process. The ecosystem advantage is also bounded here: the use case specification is 745 lines
and already answers the questions a tutorial would.

The earlier argument "Firebird is already built" was deliberately **not** used, because the
application is being rebuilt from scratch. The decision rests on fit, not on sunk cost.

## Consequences

- The schema in `db/migration` is Firebird SQL. Porting to MariaDB later means rewriting
  `V1__schema.sql` (452 lines) plus 3 configuration lines and 1 dependency — roughly half a day.
- Two Firebird-specific behaviours become project knowledge and are documented in
  `docs/schema/deviations.md`: unquoted identifiers fold to uppercase, and Flyway's own history
  table is the one lowercase-quoted exception.
- Development uses the local server (`localhost:3050`); the packaged build will use its own
  per-user database file. These cannot open the same `.FDB` at the same time.

## Revisit if

- CUBS has to become a web or multi-site application, or
- the product must be delivered on a platform where Firebird cannot be embedded, or
- examiner familiarity with MariaDB/MySQL becomes a genuine assessment criterion.
