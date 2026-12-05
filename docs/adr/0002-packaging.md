# ADR 0002 — Packaging: jpackage image + WiX installer

- **Status:** Accepted and verified end to end
- **Date:** 2026-12-05

## Context

The product must reach a customer PC as a self-contained Windows install: no JDK, no Maven,
no database server to configure, and no administrator rights.

JavaFX cannot run on a machine without JavaFX, so the runtime is bundled. JDK 21 provides
`jlink` (custom runtime) and `jpackage` (runtime + native launcher + optional installer).

## Toolchain

| Piece | Tool | Version |
|---|---|---|
| Runtime, launcher, installer driver | `jpackage` (JDK 21) | 21.0.13.0.3 |
| Windows installer compiler | WiX Toolset **v3** | 3.14.1.8722 |
| .NET runtime for WiX | .NET Framework | 4.8.1 |

**JDK 21 supports WiX 3.x only.** WiX v4/v5 support landed in JDK 24 (JDK-8319457).

## WiX is used portably, not installed

The release publishes portable binaries, which need no MSI, no UAC and no admin rights:

```
https://github.com/wixtoolset/wix3/releases/download/wix3141rtm/wix314-binaries.zip   (39.4 MB)
```

Extracted to `%LOCALAPPDATA%\cubs-tools\wix314`, this yields `candle.exe` and `light.exe`
**in the root** (not under `bin\`, which is the layout inside the installer build).
`package.ps1` prepends that folder to `PATH` for its own process only, so nothing on the
machine is changed permanently and uninstalling is `Remove-Item` on one folder.

## Verified end to end

| Check | Result |
|---|---|
| `package.ps1` | `dist/CUBS-0.1.0.exe`, 104.2 MB |
| Install (silent, per-user) | exit 0 → `%LOCALAPPDATA%\CUBS`, 204 MB |
| Start-menu shortcut | `Programs\CUBS\CUBS.lnk` (correct after `--win-menu-group 'CUBS'`) |
| Uninstall entry | "CUBS v0.1.0" |
| Launch installed app | window `CUBS · Dashboard` |
| Flyway inside the installed app | "Successfully validated 2 migrations" |
| Hibernate against Firebird | `Database version: 5.0`, started in 2.96 s |
| Uninstall (silent) | exit 0 → files, registry entry and shortcut all removed |

Sizes, measured: the full-runtime build was 204 MB installed and a 104 MB installer. With a
`jlink` runtime limited to the modules the application actually uses (48 MB), the installer is
**85 MB** and the installed footprint is **104 MB** - roughly half. The module list is in
`package.ps1`; the packaged application was installed, launched, and confirmed to validate its
migrations and connect to Firebird on that trimmed runtime.

## Two false leads, and the real cause

Installer runs failed repeatedly *before* the packaging was proven, twice with misleading
diagnoses. The corrected account matters, because both wrong conclusions are tempting.

### False lead 1 — "a pending Windows servicing reboot"

`RebootPending` was genuinely set under Component Based Servicing, and `TrustedInstaller`
was busy, so MSI installs appeared to queue indefinitely. Restarting did clear that state.
**But it did not fix the installer**, which then failed with
`createTempFile(, .tmp, ...) failed` and exit code −1.

### False lead 2 — "the workspace deny ACE blocks the bootstrapper"

The DSH workspace tree carries `DENY Everyone : DeleteSubdirectoriesAndFiles`. A WiX
bootstrapper deletes files it extracts, so this looked causal. It is **not**: that entry is
part of the DSH sandbox design and is expected, and it was never the reason for a failure.

### The actual cause — a failing drive

The workspace lived on `F:`, a **USB 3.1 SSD**. During this work it produced hundreds of
`disk` event 154 "hardware error" entries, three `disk` event 7 "bad block" records, and
finally `cubs.jar` became **unreadable** ("fatal device hardware error"), which also broke
`Get-FileHash`. Identical installer bytes failed from one folder on that drive and succeeded
from another — the signature of a degrading medium, not of software.

The project was moved to `E:` (internal Samsung 990 EVO Plus NVMe, Disk 0). Every failure
stopped immediately and the full cycle above passed from a normal build path, with no
ACL or servicing change of any kind.

**Lesson recorded:** when the same bytes behave differently depending on where they sit,
check the storage before the software. `Get-FileHash` on a build artefact is a cheap
media test.

## Other findings

1. **`--dest` must already exist.** jpackage reports "Destination directory … is not
   writable" when the directory is merely absent. Misleading message, not a permission
   problem.
2. **jpackage marks its launchers read-only**, so building under `target/` makes `mvn clean`
   fail with "Failed to delete … CUBS.exe". Output goes to `dist/` and staging to `build/`,
   both outside Maven's clean scope and both gitignored.
3. **`package.ps1` needs an ExecutionPolicy bypass** on this machine
   (`Set-ExecutionPolicy -Scope Process Bypass`) because it is unsigned.
4. **JavaFX on the classpath warns** `Unsupported JavaFX configuration: classes were loaded
   from 'unnamed module'`. A warning, not a failure. Making the app a full JPMS module
   conflicts with Spring Boot's fat-jar model and is not worth the cost here.
5. **A copy between drives can make git report every line changed** (`i/lf w/crlf`). Flyway
   normalises line endings when it computes checksums, so validation still passes; the fix is
   `git checkout -- <file>` to restore the recorded endings.

## Decision

Package with **`jpackage`, WiX 3.14 used portably**, driven by `cubs/package.ps1`, built and
run from a healthy local disk. M6 adds a `jlink` runtime plus icon and version metadata.
