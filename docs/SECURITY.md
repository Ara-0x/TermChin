# Security Policy — TermChin

> Applies to repository `Ara-0x/TermChin` and to APKs distributed through its
> GitHub Releases page.

## Supported Versions

| Version | Supported |
|---|---|
| 2.6.x – 2.7.x (signed with the current release key) | ✅ |
| 2.0.0 – 2.5.0 (signed with the retired key) | ⚠️ installable, but must be replaced — see [Migration impact](#migration-impact) |
| older | ❌ |

Only APKs downloaded from this repository's official Releases page are
supported. Builds from forks or third-party mirrors are not.

## Reporting a Vulnerability

Please **do not** open a public issue for a security problem.

- Use GitHub's private vulnerability reporting for this repository
  (Security → Report a vulnerability), or
- contact the maintainer directly.

Include: affected version, steps to reproduce, impact, and any suggested fix.
You should receive an acknowledgement within a few days. Once a fix is
released, the report can be discussed publicly.

Never include in a report: private keys, keystore files, passwords, tokens, or
any real user data.

## Release Signing

| Item | Value |
|---|---|
| Certificate owner | `CN=TermChin Release, O=TermChin, C=IR` |
| Key | 4096-bit RSA; certificate signed with `SHA384withRSA` |
| Validity | 2026-09-29 → 2056-09-21 |
| **SHA-256 fingerprint (current)** | `0d38aa655105b0af6a0c0a1d26b37dbb872d20b6b4ab63fbeb9f88aa195adda0` |
| **SHA-256 fingerprint (retired)** | `fcced2ea0574ba6c7b9536c44846c2b697e1f841507af9e4ed00ed910bbe10ff` |

Verify an APK before installing it:

```bash
apksigner verify --print-certs TermChin-vX.Y.Z.apk | grep 'SHA-256 digest'
```

On Windows both tools come from the Android SDK's `build-tools` folder, where
they are named `apksigner.bat` and `aapt.exe`
(`%ANDROID_HOME%\build-tools\36.0.0\`); add that directory to `PATH` or call
them with their full path. `apksigner` is a wrapper around the JDK, so a `java`
binary must also be available (`JAVA_HOME` or `PATH`).

The digest must equal the **current** fingerprint. The retired fingerprint is
only expected on releases up to 2.5.0 — seeing it on a newer build, or any other
digest, means the APK was not produced by this project.

Rules enforced by the build:

1. **Four environment variables, no fallbacks.** Release signing reads exactly
   `RELEASE_KEYSTORE_PATH`, `RELEASE_KEY_ALIAS`, `RELEASE_KEYSTORE_PASSWORD`,
   `RELEASE_KEY_PASSWORD`. Legacy names and `-P` overrides are not honoured, and
   there is no default keystore.
2. **Fails closed when a value is missing.** `assembleRelease` depends on the
   `verifyReleaseSigning` Gradle task, which aborts with an explicit error if any
   of the four is unset. A release artifact can never be unsigned or
   debug-signed.
3. **Fails closed when a value is wrong.** The same task then proves the four
   values work together: it opens the keystore with `RELEASE_KEYSTORE_PASSWORD`,
   requires `RELEASE_KEY_ALIAS` to be a private-key entry in it, and requires
   `RELEASE_KEY_PASSWORD` to decrypt that entry. A wrong password, a wrong
   alias, or a keystore that is not really a keystore stops the build before
   packaging begins — with the failure named — instead of failing late or
   publishing something signed by an unexpected key. CI runs this as its own
   **Signing pre-flight** step, before the tests and the build, so a rotated or
   typo'd secret fails in seconds; locally, `./gradlew verifyReleaseSigning`
   performs the same check without producing an APK.
4. **The keystore is never in Git.** It lives outside the working tree and is
   supplied to CI only as a repository secret, restored into the runner's temp
   directory for the job and deleted afterwards.
5. **CI verifies the certificate both ways.** Every build compares the built
   APK's signer SHA-256 against the current fingerprint and separately asserts
   that the retired certificate never appears. Either comparison failing stops
   the run, so a debug-signed or accidentally re-keyed APK cannot be published.
6. **No signing material may be tracked.** A CI gate fails the build if any
   `*.jks`, `*.keystore`, `*.b64`, `*.base64` or `debug.keystore` file ever
   becomes a tracked file again.
7. **A release cannot be a downgrade.** On `v*` tags, CI requires `versionName`
   to equal the tag and `versionCode` to be strictly greater than the previous
   tag's, so an older, weaker build can never be published as an update.

Debug builds use the ordinary local Android debug keystore so a fresh clone
builds with zero setup. The debug key never signs a release.

## Historical Signing-Key Incident

TermChin's early releases were signed with a certificate that was later
**committed to this public repository**, which means the private key must be
treated as permanently compromised. That key is **retired**: it no longer signs
anything, and all history reachable from the repository's branches and tags has
been cleaned so the material is gone. **2.6.0 is the first release signed with
the current key**; everything before it (2.0.0 – 2.5.0) carries the retired
certificate.

Two consequences remain, and neither can be undone retroactively:

- Copies may still exist in older clones, forks, forks' caches and mirrors.
  Rewriting this repository's history does not reach those.
- APKs signed with the retired certificate (v2.0.0–v2.5.0) remain installable
  from the Releases page, and whoever holds the retired key could still sign
  an APK that installs as an update over *those* builds only.

### Migration impact

**One-time reinstall.** Because the signing identity changed, Android refuses
to install 2.6.0 (or any later build) over a release signed with the retired key
(`INSTALL_FAILED_UPDATE_INCOMPATIBLE`). The upgrade requires: create a full ZIP
backup from the app, uninstall, install the new APK, restore the ZIP backup.
Builds signed with the *current* key update normally afterwards.

**This is not "100% secure".** Rotation removes the ongoing exposure for future
releases; it cannot un-publish a key that was already public.

## Data & Privacy

- **Four documented permissions, each narrow.** TermChin declares exactly four
  capability permissions, and a CI gate re-checks them on the **built APK**
  (`aapt dump permissions`), failing the build if anything else appears:
  - `android.permission.INTERNET` — one unauthenticated HTTPS `GET` to
    `https://api.github.com/repos/Ara-0x/TermChin/releases/latest` to learn
    whether a newer release exists, plus the optional APK download the user
    starts from the update prompt. No account, no token, no cookie, no analytics
    SDK, and **no user data** (courses, schedule, documents or preferences are
    never part of either request).
  - `android.permission.REQUEST_INSTALL_PACKAGES` — required only so the app can
    hand a downloaded, verified APK to **Android's own package installer**. It
    is not a silent-install capability: the app never invokes a package
    installer API directly, the system confirmation screen is always shown, and
    Android additionally requires the user to allow "install unknown apps" for
    TermChin in Settings before the hand-off can succeed.
  - `android.permission.POST_NOTIFICATIONS` — Android 13+ runtime permission,
    requested only when the student turns on class/exam reminders in Settings
    (never at launch). Reminders are generated and posted locally with
    `AlarmManager` + `NotificationManager`; no data leaves the device.
  - `android.permission.RECEIVE_BOOT_COMPLETED` — lets the app restore its
    local reminder alarms after reboot, app update, or clock/time-zone changes
    (Android drops alarms on those events). The receiver reads only local
    preference/enrollment data and sends nothing.

  No location, storage, contacts, camera or other device access exists. Every
  other feature of the app is offline.
- **Opening HTML/MHT files adds no permission.** `MainActivity` declares
  `ACTION_VIEW` filters for local `content://`/`file://` HTML/MHTML files so
  Android's "Open with" chooser can hand a saved portal page to TermChin (and
  `singleTop` drops a duplicate import on re-launch). Remote `http(s)` links are
  not matched. The app reads only the URI the user explicitly chose, under the
  sender's temporary read grant; it copies nothing else and requests no storage
  permission.
- **The update download is bounded and verified before the installer sees it.**
  Bytes are fetched only over HTTPS from GitHub-controlled hosts (every redirect
  is re-validated, so a `302` cannot downgrade the scheme or redirect to a
  third-party server). The transfer is capped at 200 MB, buffered into the
  app's private cache as `<name>.part` plus a small metadata file (URL, ETag,
  total), and resumes with an HTTP `Range`/`If-Range` request after a dropped
  connection instead of restarting a 15 MB file. The file is only handed to the
  installer after the ZIP/APK magic, the whole-file **SHA-256** published by the
  release (when present), the package name and a **strictly newer**
  `versionCode` all check out; a mismatch deletes the file and shows one clear
  reason. Cancelling or dismissing the prompt deletes the partial/finished
  archive. Code: `app/src/main/java/ir/courseplanner/app/update/`.
- A release that publishes no APK asset falls back to a «صفحهٔ انتشار» button:
  the app then opens the GitHub release page in the browser and downloads
  nothing itself.
- **OS backup is disabled.** The manifest sets `android:allowBackup="false"`,
  and the `dataExtractionRules` / `fullBackupContent` attributes together with
  their `res/xml/backup_rules.xml` and `res/xml/data_extraction_rules.xml`
  files are gone, so nothing can re-point the OS at an archive. The same CI
  gate inspects the **built APK** and fails unless the merged manifest still
  contains `android:allowBackup="false"`. Android Auto Backup and
  device-to-device transfer therefore never copy the app's data to a cloud
  account or another device; the only backup mechanism is the app's own
  **Settings → پشتیبان ZIP**, saved wherever the user chooses through the
  system file picker.
- **What is stored locally:** course catalog and enrollments, weekly schedule,
  documents metadata, passed courses, attendance, finished-term archives and
  preferences (Room + DataStore, both app-private internal storage), plus
  attachment copies restored from a full backup.
- **Attached files normally stay where the user put them.** A document
  attachment points at a file the user selected through Android's storage
  picker, and the app reads it only when the user opens it or exports a backup.
  When creating a full ZIP backup, readable attachments are copied into the
  archive; if a file is gone or its permission was revoked, the backup skips
  the bytes but keeps the document metadata. Restoring a ZIP writes included
  attachments into app-private `filesDir/backup_attachments/`, served through
  the existing non-exported `FileProvider` with per-URI read grants. Backup
  reading enforces entry/size caps, validates format/version/ids/enums and
  rejects duplicate or dangling references, so a malicious ZIP cannot exhaust
  memory or wipe data on parse failure; the database replacement itself runs
  in one Room transaction and rolls back on any error.
- **No data is deleted automatically.** The database is only cleared through
  explicit user actions in Settings (selective cleanup or confirming a full ZIP
  restore). Room schema changes always ship a migration; destructive
  migrations are forbidden.
- **Legacy JSON/CSV import is additive.** Re-importing the same JSON/CSV
  updates existing rows instead of duplicating them, so a legacy import cannot
  silently multiply data. Full ZIP restore is deliberately different: after
  showing the archive counts it atomically replaces every table and preference.

## Verifying a release APK

The checks CI runs on every build — usable on any APK you downloaded:

```bash
# 1) signer must be the current TermChin key (see the fingerprints above)
apksigner verify --print-certs TermChin-vX.Y.Z.apk | grep 'SHA-256 digest'

# 2) version must match what the release claims
aapt dump badging TermChin-vX.Y.Z.apk | grep -E "versionCode|versionName"

# 3) exactly four permissions (INTERNET + install hand-off + notifications +
#    boot reschedule) and no OS backup
aapt dump permissions TermChin-vX.Y.Z.apk | grep -vE 'INTERNET|REQUEST_INSTALL_PACKAGES|POST_NOTIFICATIONS|RECEIVE_BOOT_COMPLETED'
aapt dump xmltree TermChin-vX.Y.Z.apk AndroidManifest.xml | grep allowBackup

# 4) no signing material may ever be tracked in this repository
git ls-files | grep -Ei '\.(jks|keystore|b64|base64)$|(^|/)debug\.keystore'
```

Expected: (1) `0d38aa65…adda0`; (2) a `versionName` matching the release tag;
(3) the `grep -vE …` command prints **nothing** (no permission other than
`INTERNET`, `REQUEST_INSTALL_PACKAGES`, `POST_NOTIFICATIONS` and
`RECEIVE_BOOT_COMPLETED`) and the `allowBackup` line ends with
`(type 0x12)0x0`; (4) prints **nothing**. The `sha256:…` digest GitHub
shows for a release asset must also equal `sha256sum <file>.apk` — the same
digest the in-app downloader enforces before it offers to install.

## What must never be committed

- Keystores (`*.jks`, `*.keystore`), their base64 dumps (`*.b64`,
  `*.base64`), keystores named `debug.keystore`, password files (`*.pass`).
- Private keys, passwords, tokens, API keys — in any file, commit or issue.
- `local.properties`, `.env`, or anything under `.ci-secrets/`.

Rule 6 and the CI **secret-hygiene gate** enforce the first point mechanically;
the rest relies on review.
