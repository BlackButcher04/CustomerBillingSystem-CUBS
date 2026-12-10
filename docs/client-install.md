# Preparing a customer PC for CUBS

CUBS needs one thing on a new machine: a Firebird 5 database. The application itself is
self-contained — no Java, no administrator rights for the portable copy.

Follow this before letting anyone sign in.

---

## 1. Install Firebird 5

Download the **64-bit** Firebird 5 installer for Windows and run it. Accept the defaults:

- install directory `C:\Program Files\Firebird\Firebird_5_0`
- **Run as a service**, start automatically
- keep the `SYSDBA` password. If you change it from `masterkey`, record it — CUBS uses it unless told
  otherwise.

Verify it is listening:

```
netstat -an | findstr 3050
```

You should see a line ending `:3050 ... LISTENING`.

---

## 2. Create the database — CUBS does this for you

**Since 0.9.44 you can skip this step.** Start CUBS with no database present and it copies an empty
UTF8 database into place, applies its migrations and shows the first-run screen. Set
`CUBS_DB_CREATE=false` if you would rather create the database yourself.

The manual route, still valid and useful when you want the file somewhere CUBS cannot write:

Open Command Prompt and make the folder first:

```
mkdir C:\Data\CUBS
```

Then create the database:

```
"C:\Program Files\Firebird\Firebird_5_0\isql.exe" -user SYSDBA -password masterkey
```

At the `SQL>` prompt:

```
CREATE DATABASE 'C:\Data\CUBS\CUBS.FDB' USER 'SYSDBA' PASSWORD 'masterkey';
quit;
```

An empty database is correct. CUBS applies its 13 schema migrations the first time it opens, and
then shows the first-run screen where you create the administrator account.

### Using a database on another machine

Skip step 2 and point CUBS at the existing server instead — see step 4.

---

## 3. Start CUBS

Run the installer, or extract the portable zip and double-click `CUBS.exe`.

Expected sequence:

1. `CUBS · Sign in` — or the **first-run** screen if the database is new
2. Create the administrator, then sign in
3. The password is case sensitive; the account name is not

---

## 4. Pointing at a different database

CUBS reads three environment variables before it connects. Set them for the user account that runs
the application:

| Variable | Default | Meaning |
|---|---|---|
| `CUBS_DB_FILE` | `C:/Data/CUBS/CUBS.FDB` | full path to the `.fdb`, as the **server** sees it |
| `CUBS_DB_HOST` | `localhost` | machine running Firebird |
| `CUBS_DB_PORT` | `3050` | Firebird port |

Set them permanently for the current user:

```
setx CUBS_DB_HOST 192.168.1.20
setx CUBS_DB_FILE D:/Accounts/CUBS.FDB
```

`setx` affects new processes; close and reopen CUBS afterwards.

The database user and password come from `CUBS_DB_USER` and `CUBS_DB_PASSWORD` if you changed them
from the `SYSDBA` / `masterkey` default.

---

## 5. Restoring an existing database

1. Close CUBS.
2. Put the `.fbk` where CUBS can find a **staged restore** (the restore folder it reports when you
   open it), or restore it yourself with:

```
"C:\Program Files\Firebird\Firebird_5_0\gbak.exe" -c backup.fbk C:\Data\CUBS\CUBS.FDB -user SYSDBA -password masterkey
```

3. Start CUBS. If the file it expects is missing it now explains that in a window of its own, naming
   the path it tried, instead of failing silently.

---

## 6. If it still will not start

Run `cubs-diagnose.cmd` from the install folder, or from the extracted portable folder. It prints:

- which files are present
- the recorded version
- the **actual** error

The message `Failed to launch JVM` comes from the Windows launcher before CUBS code runs. Since
0.9.43 an unreachable database no longer produces it — you get a window saying which file could not
be opened.

Send the text from the diagnostic if anything remains unclear.
