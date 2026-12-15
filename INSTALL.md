# Install GymStack

GymStack 2.0.0 is a release candidate. The package targets are Windows x64, macOS Apple Silicon and Intel, and Linux x64 and ARM64. The launcher includes Java 21. A fresh app opens in **Demo** with fictional records. Use **Workspace → Switch to live workspace** to work with encrypted operational records. A returning installation opens its last selected workspace.

Published downloads remain available for [v1.7.0](https://github.com/Taha-67/GymStack/releases/tag/v1.7.0). Use the version printed on your package and its matching checksum. Candidate packages are for verification until approved for release.

## Set up a Live workspace

1. Switch to Live and follow the unlock setup. Save the Recovery Key somewhere controlled by the owner and separate from the machine. On platforms using a Workspace Passphrase, keep the passphrase and Recovery Key in separate secure places.
2. Create the Owner account before granting staff access. Give each staff member their own account with the role they need.
3. Review **Settings** for business details, currency, locale, dates, time zone, and receipt details before creating financial records.
4. Use **Workspace → Import CSV…** to preview column mappings and duplicates. Review any rows with errors before applying the batch.
5. Create a backup, export a copy with its sidecars, and verify restoration on a separate test workspace. Treat CSV and receipts as readable files containing customer data.
6. Choose **Workspace → Appearance → Obsidian** or **Sage** for the current desktop installation.

## Upgrade an existing workspace

1. In v1.7.0, export an encrypted Live backup and keep the database, checksum and key sidecar together. Verify that you have the Recovery Key or export passphrase for that copy. Keep a copy on another storage device you control.
2. Close GymStack, then extract the new portable package into a separate folder or install the matching platform package. Do not copy the workspace database into the application folder.
3. Open the candidate and unlock Live with the existing protection method. The application writes a safety snapshot before upgrading the workspace schema in place. Review existing staff, attendance, subscriptions, payments and receipts before relying on the upgraded workspace.
4. For rollback, preserve the upgraded data and use the pre-upgrade v1.7.0 backup with v1.7.0 in a separate data directory. v1.7.0 cannot open the newer schema. Export any required records created after upgrading before falling back.

For backup transfer and recovery details, see [Security and privacy](docs/SECURITY_AND_PRIVACY.md).

---

## Windows x64

- **Historical v1.7.0 verification:** Windows 11 x64 was tested on a physical workstation and in CI. The 2.0.0 candidate requires its own Windows verification.
- **Untested minimum OS:** Windows 10 x64 is outside this candidate’s verification.

1. Download `GymStack-Local-Setup.zip` and `GymStack-Local-Setup.zip.sha256` from the [stable v1.7.0 release](https://github.com/Taha-67/GymStack/releases/tag/v1.7.0) or your approved candidate package set.
2. Verify the download in PowerShell before extracting:
   ```powershell
   Get-FileHash -Algorithm SHA256 GymStack-Local-Setup.zip
   Get-Content GymStack-Local-Setup.zip.sha256
   ```
3. Right-click the ZIP in File Explorer and choose **Extract All**, keeping `GymStack.exe` beside its `app` and `runtime` folders.
4. Double-click **`GymStack.exe`**. Because the portable executable is unsigned, Microsoft Defender SmartScreen may prompt before first launch—verify the SHA-256 checksum first, then choose **More info → Run anyway** if trusted.

- **Local data folder:** `%LOCALAPPDATA%\GymStack\data` (`demo.db`, `gym.db`, `backups/`, `legacy/`, `workspace.txt`)
- **Windows ARM64 note:** Native OpenJFX 21 artifacts are not published for `win-aarch64`. Windows 11 on ARM has no native package (x64 emulation is untested).

---

## macOS (Apple Silicon arm64 & Intel x64)

- **Historical v1.7.0 verification:** Both architectures were packaged and smoke-tested in CI. Candidate verification for these architectures is pending.
- **Physical Mac testing:** Pending on both architectures. Historical verification covered the CI images used by the release.

1. Download the matching `.dmg` (`macos-arm64` for Apple Silicon or `macos-x64` for Intel) and its `.sha256` file.
2. Verify in Terminal:
   ```sh
   shasum -a 256 -c GymStack-2.0.0-macos-arm64.dmg.sha256
   ```
   *(Replace `macos-arm64` with `macos-x64` for Intel Macs.)*
3. Open the `.dmg` and drag **`GymStack.app`** into **Applications**.
4. The candidate uses an ad-hoc signature and macOS may block it until you grant an exception. For an approved package whose source and checksum you have verified, follow [Apple's per-app opening instructions](https://support.apple.com/en-us/102445).

- **Local data folder:** `~/Library/Application Support/GymStack/data`

---

## Linux (x64 & ARM64)

- **Build targets:** Ubuntu 22.04 x64 and Ubuntu 24.04 ARM64 CI images. See the candidate notes for platform checks.
- **Physical & minimum OS status:** **No physical Linux desktop has been tested yet.** Non-CI distributions (Ubuntu 24.04 x64, Debian 12+, Fedora/Arch tarballs, or non-Ubuntu ARM64 distros) follow upstream library bounds below and have not been individually tested.

### Option A — Debian / Ubuntu `.deb`
```sh
sha256sum -c GymStack-2.0.0-linux-x64.deb.sha256
sudo apt install ./GymStack-2.0.0-linux-x64.deb
```
*(Replace `x64` with `arm64` on 64-bit ARM Linux systems.)* Launch **GymStack** from your desktop menu or `/opt/gymstack/bin/GymStack`.

### Option B — Portable `.tar.gz`
```sh
sha256sum -c GymStack-2.0.0-linux-x64.tar.gz.sha256
tar -xzf GymStack-2.0.0-linux-x64.tar.gz
./GymStack/bin/GymStack
```

- **Requirements:**
  - **Linux x64:** Built on Ubuntu 22.04 LTS (`libgtk-3-0` / `libasound2`) for compatibility across Ubuntu 22.04, Ubuntu 24.04, Debian 12, and portable Fedora/Arch installs.
  - **Linux ARM64:** Requires **glibc 2.38+** (Ubuntu 24.04 LTS or newer) because upstream OpenJFX `21.0.13.1` `linux-aarch64` links against `GLIBC_2.38`, alongside GTK 3 (`libgtk-3-0t64`), X11, and OpenGL (`libgl1`, `libxtst6`, `libxrender1`, `libxi6`).
- **Local data folder:** `$XDG_DATA_HOME/GymStack/data` (defaults to `~/.local/share/GymStack/data`)

---

## Troubleshooting

- **Extract complete folders:** Do not move `GymStack.exe` or `bin/GymStack` away from their sibling `app` / `lib` and `runtime` directories.
- **Workspace already open:** GymStack locks the active workspace directory with `application.lock`. Close any existing GymStack window before relaunching or backing up files.
- **Unreadable workspace notice:** Leave the data folder intact (unreadable `.db` files are preserved under `backups/<workspace>/preserved-corrupt/` before recovery). Use **Restore backup…** or **Workspace → Backups & restore…** to recover a SHA-256 verified snapshot, then choose **Try again**.
- **Legacy workspaces:** Earlier unencrypted SQLite and supported serialized data migrate into encrypted Live storage. Preserve the read-only pre-encryption snapshot and follow the Recovery Key prompt. Imported legacy receipts keep their original currency and available historical business details.
- **Developer builds:** Run `launch.cmd` on Windows or `./launch.sh` on macOS/Linux with Java 21 installed. See `licenses/` and `runtime/legal/` for third-party notices.

- **Dependency information:** Packages include third-party notices, a CycloneDX Maven dependency SBOM, a SHA-256 inventory of bundled JARs, and the runtime build metadata. The custom Java runtime includes its own legal notices.
