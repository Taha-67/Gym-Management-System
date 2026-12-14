# GymStack Security, Privacy & Offline Authentication Boundaries

GymStack is an offline, single-device desktop application. Its security and privacy controls protect front-desk workflows, prevent accidental data corruption, and enforce role-based access within the application, while operating within the physical boundaries of a local workstation.

## 1. Staff Authentication & Session Controls

- **Password hashing:** Native builds hash staff passwords using `PBKDF2WithHmacSHA256` with `600,000` iterations, a unique 16-byte `SecureRandom` salt per account, and constant-time digest comparison (`MessageDigest.isEqual`). Passwords require 12–256 characters.
- **Role-based authorization (Service & Persistence Layers):**
  - `OperationsStore.requireScope(...)` enforces role permissions directly inside `GymService`, `GymApp`, `ImportExportDialog`, `ReportsPage`, `Forms`, `Shell` exports/prints, and `OperationsStore`, rather than relying solely on UI button/tab visibility.
  - **Owner (`OWNER`):** Full workspace control — staff management, password resets, plans, member/trainer deletion, workspace settings, CSV imports/exports, report exports/printing, backup restoration, and Live workspace unlocking.
  - **Front desk (`FRONT_DESK`):** Member registration/updates, trainer allocation, membership starts/renewals, payment recording, fee receipt exports/printing, attendance check-in/out, and trainer schedule management. Cannot view audit logs, manage staff, change workspace settings, delete records, export business reports, or restore backups.
  - **Trainer (`TRAINER`):** View their own trainer schedule only; read/write restrictions are enforced in `OperationsStore`.
- **Session expiration, locking & throttling:**
  - Sessions enforce a **30-minute idle timeout** (`IDLE_TIMEOUT_MILLIS`), a **12-hour maximum lifetime** (`MAX_SESSION_MILLIS`), and immediate invalidation on password rotation or reset via credential-salt matching.
  - Failed sign-in attempts persist across application restarts inside SQLite `metadata` (`auth_failed_attempts`, `auth_locked_until`) with bounded progressive cooldowns (`30s` at 5 failures, `5m` at 10 failures, capped at `15m` max to prevent permanent lockout).
  - Staff can rotate their own passwords (`changePassword`) and Owners can reset Front-desk/Trainer passwords (`resetStaffPassword`) with audit logging.
- **OS-Native File Protection & Key Envelope (`v1.7.0` Prep):**
  - `WindowsDataProtection` enforces Windows NTFS owner-only DACLs (`AclFileAttributeView`) alongside POSIX `0700`/`0600` permissions on macOS/Linux, and provides JNA CurrentUser DPAPI (`CryptProtectData` / `CryptUnprotectData`) protection.
  - `KeyEnvelope` wraps 256-bit random workspace keys with AES-256-GCM + AAD binding (`DPAPI + 160-bit Base32 Recovery Key` or `PBKDF2-600k Passphrase + Recovery Key`, prohibiting DPAPI auto-unlock bypass when passphrase mode is active). Integration with SQLite page encryption awaits driver selection.

## 2. Offline Local Authentication & Storage Limitations

- **SQLite encryption status:** While DPAPI/NTFS ACL protection and `KeyEnvelope` key-wrapping primitives are implemented, SQLite databases (`gym.db`, `demo.db`) and managed backups currently still write standard unencrypted SQLite files until full-database SQLite cipher integration completes.
- **No silent downgrade or custom crypto:** Encryption keys and credentials never fall back to plaintext or custom ciphers; exported PDF receipts, printed summaries, and CSV exports intentionally produce readable documents for staff/members when explicitly authorized and audited.
- **Browser demo simulation:** The web demo (`site/demo/`) stores fictional sample data and simulated staff credentials in browser `localStorage` purely for interactive evaluation. It is not a multi-user security boundary.

## 3. Recommended Local OS Security Practices

For commercial front-desk deployments handling real member data:

1. **Dedicated standard OS user account:** Run GymStack under a non-administrator front-desk OS account with restrictive directory permissions on the GymStack data folder.
2. **Full-disk encryption:** Enable **BitLocker** (Windows), **FileVault** (macOS), or **LUKS** (Linux) on the front-desk computer and any external backup drives.
3. **OS screen lock:** Configure an automatic OS screen lock (e.g. 5 minutes) in addition to GymStack's 30-minute idle session timeout.
4. **Secure backup storage:** Keep exported SHA-256 backups on encrypted, access-controlled media and treat CSV exports and PDF receipts as confidential PII.
