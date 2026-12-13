# Install GymStack

GymStack 1.2.0 runs offline with a bundled Java 21 and OpenJFX 21 runtime on **Windows x64**, **macOS (Apple Silicon & Intel)**, and **Linux (x64 & ARM64)**. Every package opens in the fictional **Demo** workspace first; open **Workspace** inside the app to switch to operational **Live** records.

---

## Windows 10 & Windows 11 (x64)

*Verification: physically tested on Windows 11 x64 and verified in GitHub Actions (`windows-latest`).*

1. Download `GymStack-Local-Setup.zip` and `GymStack-Local-Setup.zip.sha256` from the [latest release](https://github.com/Taha-67/Gym-Management-System/releases/latest).
2. Verify the download in PowerShell before extracting:
   ```powershell
   Get-FileHash -Algorithm SHA256 GymStack-Local-Setup.zip
   Get-Content GymStack-Local-Setup.zip.sha256
   ```
3. Right-click the ZIP in File Explorer and choose **Extract All**, keeping `GymStack.exe` beside its `app` and `runtime` folders.
4. Double-click **`GymStack.exe`**. Because the portable executable is unsigned, Microsoft Defender SmartScreen may prompt before first launch—verify the SHA-256 checksum first, then choose **More info → Run anyway** if trusted.

- **Local data folder:** `%LOCALAPPDATA%\GymStack\data` (`demo.ser`, `gym.ser`, `workspace.txt`)
- **Windows ARM64 note:** Native OpenJFX 21 artifacts are not published for `win-aarch64`. Windows 11 on ARM is not natively packaged in 1.2.0 (x64 emulation is untested).

---

## macOS (Apple Silicon arm64 & Intel x64)

*Verification: built and smoke-tested on GitHub Actions (`macos-latest` and `macos-15-intel`); not yet verified on physical Mac hardware.*

1. Download the matching `.dmg` (`macos-arm64` for Apple Silicon or `macos-x64` for Intel) and its `.sha256` file.
2. Verify in Terminal (`macOS 11 Big Sur` or later required):
   ```sh
   shasum -a 256 -c GymStack-1.2.0-macos-arm64.dmg.sha256
   ```
3. Open the `.dmg` and drag **`GymStack.app`** into **Applications**.
4. **Gatekeeper disclosure:** `GymStack.app` uses an ad-hoc signature and is **not Apple-notarized**. Double-clicking the first time may be blocked by Gatekeeper. To open it after verifying the SHA-256 hash, **Control-click (Right-click) `GymStack.app` in Applications → Open → Open**.

- **Local data folder:** `~/Library/Application Support/GymStack/data`

---

## Linux (x64 & ARM64)

*Verification: x64 built and smoke-tested on Ubuntu 22.04 LTS (`ubuntu-22.04` Xvfb); ARM64 built and smoke-tested on Ubuntu 24.04 LTS ARM64 (`ubuntu-24.04-arm` Xvfb). Neither has been physically tested on a Linux desktop yet.*

### Option A — Debian / Ubuntu `.deb`
```sh
sha256sum -c GymStack-1.2.0-linux-x64.deb.sha256
sudo apt install ./GymStack-1.2.0-linux-x64.deb
```
*(Replace `x64` with `arm64` on 64-bit ARM Linux systems.)* Launch **GymStack** from your desktop menu or `/opt/gymstack/bin/GymStack`.

### Option B — Portable `.tar.gz`
```sh
sha256sum -c GymStack-1.2.0-linux-x64.tar.gz.sha256
tar -xzf GymStack-1.2.0-linux-x64.tar.gz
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
- **Unreadable workspace notice:** Back up the data folder intact before modifying or restoring files, then choose **Try again**.
- **Developer builds:** Run `launch.cmd` on Windows or `./launch.sh` on macOS/Linux with Java 21 installed. See `licenses/` and `runtime/legal/` for third-party notices.
