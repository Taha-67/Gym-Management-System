# Install GymStack

GymStack 1.7.0 runs offline with a bundled Java 21, OpenJFX 21, Apache PDFBox, and SQLite Schema v5 persistence engine on **Windows x64**, **macOS (Apple Silicon & Intel)**, and **Linux (x64 & ARM64)**. Every package opens in the fictional **Demo** workspace first; open **Workspace** inside the app to switch to operational **Live** records, import/export CSV files, or manage backups.

---

## Windows 11 (x64 verified) / Windows 10 (untested)

- **Physical verification:** Tested directly on a physical Windows 11 x64 workstation and verified in GitHub Actions (`windows-latest`).
- **Untested minimum OS:** Windows 10 x64 meets upstream OpenJFX 21 / Eclipse Temurin 21 requirements, though Windows 10 itself has not been physically tested.

1. Download `GymStack-Local-Setup.zip` and `GymStack-Local-Setup.zip.sha256` from the [latest release](https://github.com/Taha-67/GymStack/releases/latest).
2. Verify the download in PowerShell before extracting:
   ```powershell
   Get-FileHash -Algorithm SHA256 GymStack-Local-Setup.zip
   Get-Content GymStack-Local-Setup.zip.sha256
   ```
3. Right-click the ZIP in File Explorer and choose **Extract All**, keeping `GymStack.exe` beside its `app` and `runtime` folders.
4. Double-click **`GymStack.exe`**. Because the portable executable is unsigned, Microsoft Defender SmartScreen may prompt before first launch—verify the SHA-256 checksum first, then choose **More info → Run anyway** if trusted.

- **Local data folder:** `%LOCALAPPDATA%\GymStack\data` (`demo.db`, `gym.db`, `backups/`, `legacy/`, `workspace.txt`)
- **Windows ARM64 note:** Native OpenJFX 21 artifacts are not published for `win-aarch64`. Windows 11 on ARM is not natively packaged in 1.7.0 (x64 emulation is untested).

---

## macOS (Apple Silicon arm64 & Intel x64)

- **CI verification:** Built, ad-hoc signed, packaged as `.dmg`, and smoke-tested on GitHub Actions (`macos-latest` for `arm64` and `macos-15-intel` for `x64`).
- **Physical & minimum OS status:** **No physical Mac hardware has been tested yet.** `macOS 11 Big Sur` or later is the upstream OpenJFX 21 minimum requirement; earlier macOS versions outside the CI VM images are untested.

1. Download the matching `.dmg` (`macos-arm64` for Apple Silicon or `macos-x64` for Intel) and its `.sha256` file.
2. Verify in Terminal:
   ```sh
   shasum -a 256 -c GymStack-1.7.0-macos-arm64.dmg.sha256
   ```
   *(Replace `macos-arm64` with `macos-x64` for Intel Macs.)*
3. Open the `.dmg` and drag **`GymStack.app`** into **Applications**.
4. **Opening an unnotarized app (current Apple Gatekeeper guidance):** `GymStack.app` uses an ad-hoc signature and is **not Apple-notarized**. Following current Apple guidance for macOS Sequoia 15+ (where *Control-click → Open* no longer bypasses Gatekeeper):
   1. Try opening **`GymStack.app`** once from **Applications** (Finder), then click **OK** (or **Done**) on the warning dialog.
   2. Choose **Apple menu () → System Settings → Privacy & Security**, then scroll to **Security**.
   3. Next to the blocked `GymStack.app` notice (shown for roughly an hour after the attempt), click **Open Anyway**, enter your Mac login password when prompted, and confirm to allow future launches.

- **Local data folder:** `~/Library/Application Support/GymStack/data`

---

## Linux (x64 & ARM64)

- **CI verification:** Built and smoke-tested headless under Xvfb in GitHub Actions (`ubuntu-22.04` for x64 and `ubuntu-24.04-arm` for ARM64).
- **Physical & minimum OS status:** **No physical Linux desktop has been tested yet.** Non-CI distributions (Ubuntu 24.04 x64, Debian 12+, Fedora/Arch tarballs, or non-Ubuntu ARM64 distros) follow upstream library bounds below and have not been individually tested.

### Option A — Debian / Ubuntu `.deb`
```sh
sha256sum -c GymStack-1.7.0-linux-x64.deb.sha256
sudo apt install ./GymStack-1.7.0-linux-x64.deb
```
*(Replace `x64` with `arm64` on 64-bit ARM Linux systems.)* Launch **GymStack** from your desktop menu or `/opt/gymstack/bin/GymStack`.

### Option B — Portable `.tar.gz`
```sh
sha256sum -c GymStack-1.7.0-linux-x64.tar.gz.sha256
tar -xzf GymStack-1.7.0-linux-x64.tar.gz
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
- **Upgrading from v1.2.0–v1.7.0:** Legacy `.ser` archives and earlier unencrypted SQLite schemas upgrade automatically on `v1.7.0-SNAPSHOT`+ into encrypted Live SQLite Schema v5 storage (ChaCha20-Poly1305) while preserving a read-only pre-encryption snapshot in `backups/live/pre-encryption/`. Save the generated **160-bit Recovery Key** shown on first Live launch or migration. Pre-v1.4.0 historical payments retain `INR` currency formatting even if workspace currency is changed later, and legacy receipts omit post-hoc gym/member contact fabrication. See [Security & privacy](docs/SECURITY_AND_PRIVACY.md) for offline authentication limits and OS full-disk encryption guidance.
- **Developer builds:** Run `launch.cmd` on Windows or `./launch.sh` on macOS/Linux with Java 21 installed. See `licenses/` and `runtime/legal/` for third-party notices.
