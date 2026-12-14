# GymStack Security, Privacy & Offline Authentication Boundaries

GymStack is an offline, single-device desktop application. Its security and privacy controls protect front-desk workflows, prevent accidental data corruption, and enforce role-based access within the application, while operating within the physical boundaries of a local workstation.

## 1. Staff Authentication & Session Controls

- **Password hashing:** Native builds hash staff passwords using `PBKDF2WithHmacSHA256` with `600,000` iterations, a unique 16-byte `SecureRandom` salt per account, and constant-time digest comparison (`MessageDigest.isEqual`). Passwords require 12–256 characters.
- **Role-based authorization (Service & Persistence Layers):**
  - `OperationsStore.requireScope(...)` enforces role permissions directly inside `GymService`, `GymApp`, and `OperationsStore`, rather than relying solely on UI button/tab visibility.
  - **Owner (`OWNER`):** Full workspace control — staff management, password resets, plans, member/trainer deletion, workspace settings, CSV imports/exports, backup restoration, and Live workspace unlocking.
  - **Front desk (`FRONT_DESK`):** Member registration/updates, trainer allocation, membership starts/renewals, payment recording, attendance check-in/out, and trainer schedule management. Cannot view audit logs, manage staff, change workspace settings, delete records, or restore backups.
  - **Trainer (`TRAINER`):** View their own trainer schedule only; read/write restrictions are enforced in `OperationsStore`.
- **Session expiration & locking:**
  - Sessions enforce a **30-minute idle timeout** (`IDLE_TIMEOUT_MILLIS`) and a **12-hour maximum lifetime** (`MAX_SESSION_MILLIS`). Expired sessions invalidate automatically and re-lock a protected Live workspace.
  - Failed sign-in attempts trigger exponential/fixed cooldown throttling (5 failed attempts lock sign-in for 30 seconds).
  - Staff can rotate their own passwords (`changePassword`) and Owners can reset Front-desk/Trainer passwords (`resetStaffPassword`) with audit logging.

## 2. Offline Local Authentication Limitations

- **No encryption at rest inside SQLite:** `gym.db` and `demo.db` store business records in standard SQLite Schema v5 tables so backups, migrations, and recovery remain transparent and reliable. Anyone with OS-level administrator privileges or direct filesystem read access to `%LOCALAPPDATA%\GymStack\data` (Windows), `~/Library/Application Support/GymStack/data` (macOS), or `~/.local/share/GymStack/data` (Linux) can read the database file outside GymStack.
- **Browser demo simulation:** The web demo (`site/demo/`) stores fictional sample data and simulated staff credentials in browser `localStorage` purely for interactive evaluation. It is not a multi-user security boundary.

## 3. Recommended Local OS Security Practices

For commercial front-desk deployments handling real member data:

1. **Dedicated standard OS user account:** Run GymStack under a non-administrator front-desk OS account with restrictive directory permissions on the GymStack data folder.
2. **Full-disk encryption:** Enable **BitLocker** (Windows), **FileVault** (macOS), or **LUKS** (Linux) on the front-desk computer and any external backup drives.
3. **OS screen lock:** Configure an automatic OS screen lock (e.g. 5 minutes) in addition to GymStack's 30-minute idle session timeout.
4. **Secure backup storage:** Keep exported SHA-256 backups on encrypted, access-controlled media and treat CSV exports and PDF receipts as confidential PII.
