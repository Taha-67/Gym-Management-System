# GymStack — Cross-Platform Architecture & Commercial Readiness Assessment

> This assessment records the v1.7.0 baseline and earlier roadmap. See [2.0.0 commercial readiness](v2-commercial-readiness.md) and [candidate notes](releases/v2.0.0.md) for current scope and approvals.

## 1. Cross-Platform Architecture Audit

GymStack uses Java 21, OpenJFX 21 (`javafx-controls`, `javafx-graphics`, `javafx-base`), Eclipse Temurin `jlink` custom runtime images, and `jpackage` native bundles.

### Existing Portable Foundations (Preserved)
- **Domain, reporting & persistence:** Pure Java 21 (`LocalDate`, `BigDecimal`, `StandardCharsets.UTF_8`, `Files.createTempFile`, `FileDescriptor.sync()`, `ATOMIC_MOVE`, `FileChannel.tryLock()`). Works identically on NTFS (Windows), APFS (macOS), and ext4/XFS/Btrfs (Linux).
- **UI & typography:** Embedded `Inter` font family (`Inter-Regular.ttf`, `Inter-Medium.ttf`, `Inter-SemiBold.ttf`) and dark vector iconography render consistently across Prism D3D (Windows), Metal/ES2 (macOS), and GTK/OpenGL/SW (Linux).
- **Native window frame isolation:** `WindowsCaption.java` isolates JNA (`user32` / `dwmapi`) dark caption tinting behind an explicit `os.name.startsWith("Windows")` guard and catches `LinkageError | SecurityException`, leaving macOS and Linux stages cleanly functional without Win32 calls.

### Cross-Platform Adaptations Implemented on `feature/cross-platform`
1. **OS-native data directories (`PortableLauncher.java` + `PortableLauncherTest.java`):**
   - **Windows:** `%LOCALAPPDATA%\GymStack\data` (fallback `%USERPROFILE%\AppData\Local\GymStack\data`) — 100% preserved for existing v1.1.x Demo/Live records.
   - **macOS:** `~/Library/Application Support/GymStack/data`.
   - **Linux / Unix:** `$XDG_DATA_HOME/GymStack/data` (when absolute, per XDG Base Directory Specification) with fallback `~/.local/share/GymStack/data`.
2. **Platform-accurate UI shortcut labels (`Shell.java`):**
   - Global search indicator displays `Cmd + K` on macOS and `Ctrl + K` on Windows/Linux (matching JavaFX `KeyEvent.isShortcutDown()`).
   - Navigation history tooltips show `Option+Left` / `Option+Right` on macOS and `Alt+Left` / `Alt+Right` on Windows/Linux.
   - Defensive `Files.isDirectory(...)` guard before setting `FileChooser.setInitialDirectory(...)` so native Cocoa/GTK file dialogs do not throw if a profile directory is relocated.
3. **Developer & distribution tooling (`launch.sh`, `scripts/package-unix.sh`, `scripts/verify-unix.sh`, `.github/workflows/cross-platform.yml`):**
   - POSIX developer launcher (`./launch.sh`) alongside Windows `launch.cmd`.
   - Automated `jlink` + `jpackage` packaging and startup verification across:
     - **Windows x64** (`windows-latest`): portable `GymStack-Local-Setup.zip` + `.sha256`
     - **Linux x64** (`ubuntu-22.04`): `.tar.gz` portable bundle + `.deb` Debian/Ubuntu package + `.sha256`
     - **Linux ARM64** (`ubuntu-24.04-arm`): `.tar.gz` portable bundle + `.deb` package + `.sha256`
     - **macOS Apple Silicon arm64** (`macos-latest`): ad-hoc signed `GymStack.app` packaged in `.dmg` + `.sha256`
     - **macOS Intel x64** (`macos-15-intel`): ad-hoc signed `GymStack.app` packaged in `.dmg` + `.sha256`

---

## 2. Platform Support & Verification Honesty Matrix

| Target Platform & Arch | OpenJFX 21.0.13.1 Classifier | Packaging Format | Verification Distinction | Known Caveats |
|---|---|---|---|---|
| **Windows 11 x64** | `win` (Maven Central verified) | Portable `.zip` + `.sha256` | Real workstation + GitHub Actions `windows-latest` (Windows 10 x64 untested min) | Unsigned EXE shows SmartScreen prompt without Authenticode cert |
| **macOS Apple Silicon (arm64)** | `mac-aarch64` (Maven Central verified) | `.dmg` (`GymStack.app`, ad-hoc `codesign -`) | GitHub Actions `macos-latest` CI (no physical Mac; macOS 11+ untested min) | Ad-hoc signed, not notarized; requires System Settings -> Privacy & Security -> Open Anyway until Apple notarized |
| **macOS Intel (x64)** | `mac` (Maven Central verified) | `.dmg` (`GymStack.app`, ad-hoc `codesign -`) | GitHub Actions `macos-15-intel` CI (no physical Mac; macOS 11+ untested min) | Same Gatekeeper System Settings -> Privacy & Security -> Open Anyway flow until Apple notarized |
| **Linux x64** | `linux` (Maven Central verified) | `.tar.gz` portable + `.deb` | GitHub Actions `ubuntu-22.04` Xvfb CI (no physical Linux desktop verified) | Built on Ubuntu 22.04 LTS (`libasound2`) for 22.04/Debian 12 &amp; 24.04 compatibility; Fedora/Arch users should use `.tar.gz` |
| **Linux ARM64** | `linux-aarch64` (Maven Central verified) | `.tar.gz` portable + `.deb` | GitHub Actions `ubuntu-24.04-arm` Xvfb CI (no physical ARM64 Linux verified) | Verified that OpenJFX `21.0.13.1` `linux-aarch64` requires `GLIBC_2.38+` (`ubuntu-24.04-arm` passes; `ubuntu-22.04-arm` fails with `GLIBC_2.38 not found`) |
| **Windows ARM64** | **None on Maven Central (`404 Not Found`); BellSoft Liberica JDK 21 Full has no Windows ARM64 build** | **Not natively packaged** | **Unverified / Unsupported natively** | Windows 11 ARM64 lacks upstream OpenJFX 21 native binaries; x64 package runs only via Windows ARM x64 emulation (untested) |

---

## 3. Commercial Readiness Assessment

### A. Licensing & Intellectual Property Obligations
- **Runtime & UI (`Eclipse Temurin 21` + `OpenJFX 21.0.13.1`):** Both are licensed under **GPLv2 with the Classpath Exception (GPLv2+CE)**, which permits commercial proprietary or open-source application distribution alongside bundled runtime images provided OpenJDK/OpenJFX legal notices (`runtime/legal`, `licenses/OpenJFX/`) and source links/offers are preserved (already included).
- **JNA (`5.18.1`):** Dual-licensed **LGPL-2.1 or Apache-2.0**. Keeping JNA cleanly separated as a bundled dependency JAR under `app/` satisfies Apache-2.0/LGPL attribution (preserve `licenses/` notices).
- **SQLite3MultipleCiphers JDBC (`io.github.willena:sqlite-jdbc:3.53.4.0`, bundling `SQLite3MultipleCiphers 2.4.0` / SQLite `3.53.4`) & Apache PDFBox (`3.0.8`):** Licensed under **Apache-2.0** (upstream cipher components MIT/Apache-2.0 compatible; bundled dependency JARs under `app/`, attributed in `licenses/README.md`).
- **Fonts & Visual Assets (`licenses/README.md`):**
  - `Inter`: SIL Open Font License 1.1 (retain `Inter-OFL.txt`; cannot sell the font files standalone).
  - Dashboard/record-screen gym visual (`dashboard-gym.png`, `gym.webp`): Owner-supplied mockup image subject to OpenAI Terms of Use.
  - Historical showcase photography credits: Unsplash / Pexels notices retained in `licenses/README.md`.
- **Gap identified:** The repository currently has **no root `LICENSE` file or commercial EULA**. Add a clear product license (commercial proprietary EULA or chosen OSS license) before commercial release.

### B. OS Security, Signing & Distribution Trust
- **Windows:** Distributing commercially requires an Authenticode Code Signing certificate (or Microsoft Trusted Signing) plus `.msi` / per-user silent installer alongside the portable ZIP so Windows Defender SmartScreen stops flagging unknown publishers.
- **macOS:** Commercial distribution outside the App Store requires a paid **Apple Developer Program** membership (`$99/yr`), **`Developer ID Application`** + **`Developer ID Installer`** signing inside `jpackage`, hardened runtime entitlements for JVM JIT (`com.apple.security.cs.allow-jit`, `allow-unsigned-executable-memory`, `disable-library-validation`), and **`xcrun notarytool`** stapling before `.dmg` / `.pkg` release. Never instruct end users to bypass Gatekeeper permanently or strip quarantine globally.
- **Linux:** Publish GPG-signed APT/RPM repositories, Flatpak (Flathub, sandboxed portal permissions for `FileChooser` & storage), or signed AppImage releases alongside `.tar.gz` / `.deb`.

### C. Data Reliability & Storage Evolution
- **Current mechanism (`v1.7.0` `FileGymStore` + `OperationsStore` + `KeyEnvelope` + `WindowsDataProtection` + `SqliteDatabase` Schema v5):** Stores all Live domain records, workspace preferences, historical transaction currencies, immutable receipt issuance snapshots, monotonic receipt sequence high-water marks, gym branding logos, staff credentials (`PBKDF2WithHmacSHA256`, `600,000` iterations), attendance visits, trainer schedules, and audit history inside **ChaCha20-Poly1305 page-encrypted SQLite Schema v5** (`gym.db`) with a 256-bit DEK protected by Windows CurrentUser DPAPI or PBKDF2-600k Workspace Passphrase + 160-bit Recovery Key, NTFS owner-only DACLs / POSIX `0700`/`0600` permissions, encrypted `VACUUM INTO` rolling/manual/safety backups + `.sha256` / `.key.enc` sidecars, external backup export checks, and crash-safe `v1.2.0–v1.6.0` migration. See [Security & privacy](SECURITY_AND_PRIVACY.md) for offline boundary and SSD non-erasure disclosures.

### D. Commercial Packaging & Operational Gaps (Remaining)
- Automated silent/in-app update checks and signed differential updates.
- Opt-in local diagnostic bundle export (crash logs without PII) and multi-user role/staff audit trails.
- Account/entitlement or offline signed license verification (only when commercial monetization is approved).

---

## 4. Prioritized Commercial & Cross-Platform Roadmap

| Priority | Workstream | Scope & Rationale |
|---|---|---|
| **P0 (Completed in v1.3.0)** | **Storage Migration & Backup Safety** | Implemented SQLite persistence (`demo.db` / `gym.db`), atomic `.ser` → `legacy/` migration, rolling SHA-256 backups, and in-app restore UI |
| **P1 (Completed in v1.4.0)** | **Internationalization, PDF Receipts, CSV Transfer & Reporting** | Implemented workspace currency/locale/timezone/date configuration (Schema v4) with locale-aware fee parsing, immutable receipt issuance snapshots, monotonic receipt numbering preserved across restores, branded printable PDF receipts with non-Latin script disclosure, transactional CSV import with concurrency staleness check + formula-safe exports, and date-filtered Revenue/Plans/Renewals/Ledger business reports |
| **P1 (Completed in v1.5.0)** | **Operations Workspace & Staff Roles** | Added dedicated Operations UI (attendance check-in/out, trainer schedules, renewals, staff accounts, audit log) in SQLite Schema v5 with browser demo parity and restored centered tables |
| **P0 (Completed in v1.6.0)** | **Commercial Security, Privacy & Performance Hardening** | Added 30-min idle / 12-hour session expiration, password rotation/reset, service-layer `AccessGuard` RBAC enforcement, POSIX `0700`/`0600` data/backup permissions, Live re-lock on backup restore, `GymOverview` pre-indexing (`4.5x` faster on 5,000-member benchmark), SQLite operations range indexes, and [Security & privacy](SECURITY_AND_PRIVACY.md) boundary docs |
| **P0 (Pre-Commercial Must-Have)** | **Code Signing & Notarization** | Obtain Windows Trusted Signing / Authenticode + Apple Developer ID + `notarytool` stapling; publish GPG-signed `.deb`/`.rpm` checksums |
| **P0 (Pre-Commercial Must-Have)** | **Root Licensing & EULA** | Add top-level `LICENSE` / EULA and in-app Third-Party Notices viewer matching `licenses/README.md` |
| **P1 (Next Release Quality)** | **Real-Device macOS & Linux QA** | Verify HiDPI scaling, Cocoa/GTK native file dialogs, Sleep/Wake locking, and dark appearance on physical Mac & Linux machines |
| **P2 (Distribution Scale)** | **Windows ARM64 + Auto-Updater** | Evaluate Liberica Full / JFX 23+ `win-aarch64` builds when OpenJFX supports it, add Sparkle/WinGet/Homebrew/Flathub update feeds |
| **P3 (Monetization Readiness)** | **Entitlements & Cloud Sync (Optional)** | Add offline-resilient licensing, multi-branch sync, and crash diagnostics only upon explicit commercial approval |
