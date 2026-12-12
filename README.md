<p align="center"><img src="docs/gymstack-logo.svg" width="52" height="52" alt="GymStack mark"></p>

<h1 align="center">GymStack</h1>
<p align="center"><strong>The gym, in view.</strong><br>Local operations for a single-branch gym, on one Windows workstation.</p>

<p align="center">
  <a href="https://github.com/Taha-67/Gym-Management-System/releases/latest/download/GymStack-Local-Setup.zip"><strong>Download for Windows x64</strong></a>
  · <a href="https://taha-67.github.io/Gym-Management-System/">Product website</a>
  · <a href="https://taha-67.github.io/Gym-Management-System/demo/">Interactive browser demo</a>
</p>

<a href="https://taha-67.github.io/Gym-Management-System/"><img src="site/assets/dashboard.webp" width="1600" alt="Native GymStack dashboard showing member totals, revenue, a five-entry renewal queue and recent activity"></a>

<p align="center"><sub>Native JavaFX application · Fictional Demo workspace</sub></p>

## From overview to the record

The overview brings together membership status, collections, upcoming expirations and recent activity. Select a revenue period to compare three, six or twelve months, or all history. Select an individual bar to open the exact amount, recorded payments and corresponding receipt details.

<picture>
  <source media="(prefers-reduced-motion: reduce)" srcset="site/assets/revenue-month.webp">
  <img src="site/assets/workflow.webp" width="820" alt="Native GymStack workflow showing navigation, revenue period selection and monthly drill-down">
</picture>

[Open the original workflow recording](docs/final-desktop/interaction.mp4) · [See the latest native renewal checks](docs/final-desktop/exact-dashboard/VERIFICATION.md)

## Run the front desk

| Workflow | What you can do |
| --- | --- |
| **Members and trainers** | Register and edit members, search the directory and assign a trainer. View trainer rosters, specialties and remaining capacity. |
| **Plans and subscriptions** | Define plan fees and durations, control availability and add subscriptions. Filter by membership status or unpaid fees. |
| **Renewals** | Open upcoming expirations, record outstanding fees and renew subscriptions. Paid and Pay share the same column. The outlook shows later expirations when the queue is short. |
| **Payments and receipts** | Record a fee using cash, UPI, card or bank transfer. Open the payment record and save its receipt as a text file. |
| **Daily schedule and activity** | Open the date control to review starts, expirations and collections for a chosen day. Recent activity and full history link to the related records when available. |
| **Settings** | Edit the local gym profile, branch details, business hours, default payment method and renewal notification preference. |
| **Navigation and exports** | Use global search and Back or Forward to move across records. Export workspace records as text from the toolbar. |

## Native gallery

| Members and training | Memberships and collections |
| --- | --- |
| [![Members directory](site/assets/members.webp)](site/assets/members.webp) | [![Memberships directory](site/assets/memberships.webp)](site/assets/memberships.webp) |
| [![Trainer directory](site/assets/trainers.webp)](site/assets/trainers.webp) | [![Payments ledger](site/assets/payments.webp)](site/assets/payments.webp) |

<details>
<summary>Open plans, schedule, settings and receipt captures</summary>

| Plans and schedule | Preferences and receipt |
| --- | --- |
| [![Plan catalog](site/assets/plans.webp)](site/assets/plans.webp) | [![Workspace settings](site/assets/workspace-settings.webp)](site/assets/workspace-settings.webp) |
| [![Daily schedule](site/assets/daily-schedule.webp)](site/assets/daily-schedule.webp) | [![Payment receipt details](site/assets/receipt-details.webp)](site/assets/receipt-details.webp) |

[Monthly collections](site/assets/revenue-month.webp) · [Activity history](site/assets/activity-history.webp) · [Subscription form](site/assets/subscription-form.webp)

</details>

## Choose a workspace

- **Demo** starts with fictional records so you can explore operational workflows. The Workspace menu can reset those records.
- **Live** keeps the gym’s own records in a separate local file. Both workspaces have independent settings.
- The browser demo uses fictional browser-local records and representative workflows. Use **Reset Demo** to restore the sample workspace. The Windows download runs the native JavaFX application and keeps Demo and Live separate.

| Shortcut | Native action |
| --- | --- |
| `Ctrl+K` | Open global search |
| `Ctrl+F` | Focus the current record filter or search |
| `Alt+Left` / `Alt+Right` | Navigate Back / Forward |
| `Esc` | Dismiss the current menu, popup or dialog |

## Install on Windows

1. Download the latest published [GymStack-Local-Setup.zip](https://github.com/Taha-67/Gym-Management-System/releases/latest/download/GymStack-Local-Setup.zip). Compare its SHA-256 with the [published checksum](https://github.com/Taha-67/Gym-Management-System/releases/latest/download/GymStack-Local-Setup.zip.sha256).
2. Extract the complete ZIP. Open the extracted **GymStack** folder and double-click **GymStack.exe**.
3. Start with Demo or switch to Live from **Workspace**.

The portable package supplies Java 21 and JavaFX. Ordinary operation and exports run locally. See [INSTALL.md](INSTALL.md) for requirements, saved data and troubleshooting.

## Under the hood

**JavaFX views → domain services → local files.** JavaFX renders the dashboard, dialogs and management screens. Domain services validate memberships, trainer capacity and payment records. The file store validates save data, stages replacements atomically and locks the active data directory. The portable launcher uses `%LOCALAPPDATA%\GymStack\data` for Demo, Live, preferences and window state.

For development, use a Java 21 JDK on Windows. Run `launch.cmd` to start the project. The Maven Wrapper resolves dependencies for developer builds.

```powershell
.\mvnw.cmd verify
.\mvnw.cmd '-Dgymstack.desktopTest=true' verify
.\scripts\package-local-setup.ps1
```

The showcase and demo can be checked with Chromium and Node.js 22.12 or later.

```sh
npm --prefix tests/browser ci
npm exec --prefix tests/browser -- playwright install chromium
npm --prefix tests/browser test
```

[Design and structure](DESIGN.md) · [Windows builds](https://github.com/Taha-67/Gym-Management-System/actions/workflows/windows.yml) · [Latest release](https://github.com/Taha-67/Gym-Management-System/releases/latest)

## License and assets

The repository currently has no project-wide license. Third-party notices cover Temurin, JavaFX, Maven Wrapper, Inter, JNA and the bundled visual assets. [Third-party notices and provenance](licenses/README.md)
