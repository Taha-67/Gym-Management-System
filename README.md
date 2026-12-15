<h1>
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/brand/hero-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/brand/hero.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/brand/hero-mobile.svg">
  <img src="docs/readme/brand/hero.svg" width="100%" alt="GymStack. The gym, in view. Members, renewals and collections on your front-desk computer across Windows, macOS and Linux.">
</picture>
</h1>

<p align="center">
  <a href="https://taha-67.github.io/GymStack/#download"><img src="docs/readme/links/download.svg" width="146" alt="Download GymStack v2.0.0"></a>
  <a href="https://taha-67.github.io/GymStack/"><img src="docs/readme/links/website.svg" width="146" alt="Product website"></a>
  <a href="https://taha-67.github.io/GymStack/demo/"><img src="docs/readme/links/demo.svg" width="146" alt="Interactive browser demo"></a>
  <a href="https://github.com/Taha-67/GymStack/releases/latest"><img src="docs/readme/links/release.svg" width="146" alt="Latest release"></a>
  <a href="INSTALL.md"><img src="docs/readme/links/install.svg" width="146" alt="Installation guide"></a>
</p>

> GymStack **v2.0.0** is live on [GitHub Releases](https://github.com/Taha-67/GymStack/releases/tag/v2.0.0). See the [v2.0.0 release notes](docs/releases/v2.0.0.md) and [upgrade guide](INSTALL.md#upgrade-an-existing-workspace) if upgrading from [v1.7.0](https://github.com/Taha-67/GymStack/releases/tag/v1.7.0).

GymStack is an offline desktop application for single-branch gyms running natively on **Windows x64, macOS (Apple Silicon &amp; Intel) and Linux (x64 &amp; ARM64)**. The JavaFX application stores records locally on the front-desk computer. The interactive browser demo runs representative workflows with fictional, browser-local data.

[Gym operations](#gym-operations) · [Native gallery](#native-gallery) · [System design](#system-design) · [Install &amp; setup](#install-and-setup) · [Project documentation](#project-documentation)

<h2 id="gym-operations">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/chapters/chapter-01-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/chapters/chapter-01.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/chapters/chapter-01-mobile.svg">
  <img src="docs/readme/chapters/chapter-01.svg" width="100%" loading="lazy" alt="01 / Gym operations">
</picture>
</h2>

The diagrams illustrate application behavior with fictional examples. Open any diagram to view it at full size.

<a href="docs/readme/panels/overview.svg">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/panels/overview-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/panels/overview.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/panels/overview-mobile.svg">
  <img src="docs/readme/panels/overview.svg" width="100%" loading="lazy" alt="Overview. Membership status, collections and recent activity lead to the appropriate records. The queue highlights terms due for renewal.">
</picture>
</a>

<a href="docs/readme/panels/revenue.svg">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/panels/revenue-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/panels/revenue.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/panels/revenue-mobile.svg">
  <img src="docs/readme/panels/revenue.svg" width="100%" loading="lazy" alt="Collections. The revenue chart draws monthly bars, then opens monthly collections with the exact total, payment count and a link to Payments.">
</picture>
</a>

Choose a three-, six-, or twelve-month period or all history. Open a bar to inspect its exact amount and payment records. Recent activity can open the record behind an event.

<a href="docs/readme/panels/people.svg">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/panels/people-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/panels/people.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/panels/people-mobile.svg">
  <img src="docs/readme/panels/people.svg" width="100%" loading="lazy" alt="Members and trainers. Select Allocate from a member record and check a trainer roster and remaining capacity before assigning the trainer.">
</picture>
</a>

<a href="docs/readme/panels/plans.svg">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/panels/plans-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/panels/plans.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/panels/plans-mobile.svg">
  <img src="docs/readme/panels/plans.svg" width="100%" loading="lazy" alt="Plans and subscriptions. Choose a plan with a fee and duration, select a member and set a subscription start date.">
</picture>
</a>

<a href="docs/readme/panels/renewals.svg">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/panels/renewals-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/panels/renewals.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/panels/renewals-mobile.svg">
  <img src="docs/readme/panels/renewals.svg" width="100%" loading="lazy" alt="Membership lifecycle. Upcoming and active terms progress toward expiration. The renewal queue brings expiring subscriptions into view and shows the outlook for later renewals.">
</picture>
</a>

<a href="docs/readme/panels/payments.svg">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/panels/payments-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/panels/payments.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/panels/payments-mobile.svg">
  <img src="docs/readme/panels/payments.svg" width="100%" loading="lazy" alt="Payments and receipts. An unpaid subscription offers Pay; recording a fee changes it to Paid. Open the stored payment to see the receipt details.">
</picture>
</a>

A fee can be recorded as cash, UPI, card or bank transfer with sequential receipt numbering and preserved historical transaction currency. Generate branded printable PDF receipts or export plain-text copies.

<a href="docs/readme/panels/reports.svg">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/panels/reports-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/panels/reports.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/panels/reports-mobile.svg">
  <img src="docs/readme/panels/reports.svg" width="100%" loading="lazy" alt="Business reporting. Review date-filtered revenue, plan performance, renewals and tax-ready payment ledgers with PDF, CSV and print exports.">
</picture>
</a>

<a href="docs/readme/panels/calendar.svg">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/panels/calendar-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/panels/calendar.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/panels/calendar-mobile.svg">
  <img src="docs/readme/panels/calendar.svg" width="100%" loading="lazy" alt="Calendar and daily schedule. Select a date to see business hours, subscription starts and expirations, and recorded collections.">
</picture>
</a>

<a href="docs/readme/panels/settings.svg">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/panels/settings-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/panels/settings.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/panels/settings-mobile.svg">
  <img src="docs/readme/panels/settings.svg" width="100%" loading="lazy" alt="Global and receipt settings. Save workspace locale, currency, timezone, date format, gym logo, Tax/GST ID, receipt prefix and hours per workspace.">
</picture>
</a>

<a href="docs/readme/panels/search.svg">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/panels/search-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/panels/search.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/panels/search-mobile.svg">
  <img src="docs/readme/panels/search.svg" width="100%" loading="lazy" alt="Global search and navigation. Ctrl+K opens quick search. Select a matching record and use Back or Forward to return through history.">
</picture>
</a>

<a href="docs/readme/panels/workspaces.svg">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/panels/workspaces-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/panels/workspaces.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/panels/workspaces-mobile.svg">
  <img src="docs/readme/panels/workspaces.svg" width="100%" loading="lazy" alt="Demo and Live. Demo contains resettable fictional records and Live holds operational records. Each workspace has its own saves and preferences.">
</picture>
</a>

<a href="docs/readme/panels/exports.svg">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/panels/exports-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/panels/exports.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/panels/exports-mobile.svg">
  <img src="docs/readme/panels/exports.svg" width="100%" loading="lazy" alt="CSV import, export and PDF generation. Preview CSV mappings with duplicate detection, commit atomically after a safety backup, and export formula-safe CSVs or branded PDFs.">
</picture>
</a>

| Shortcut | Native action |
| --- | --- |
| `Ctrl+K` | Open global search |
| `Ctrl+F` | Focus the current record filter or search |
| `Alt+Left` / `Alt+Right` | Navigate Back or Forward |
| `Esc` | Dismiss the current menu, popup or dialog |

<h2 id="native-gallery">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/chapters/chapter-02-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/chapters/chapter-02.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/chapters/chapter-02-mobile.svg">
  <img src="docs/readme/chapters/chapter-02.svg" width="100%" loading="lazy" alt="02 / Native gallery">
</picture>
</h2>

[![Native GymStack Dashboard with revenue, membership status and five renewal rows](site/assets/dashboard.webp)](site/assets/dashboard.webp)

<sub>Native JavaFX application · Shared page banner · Captured on Windows 11 x64 in Demo workspace</sub>

| People and plans | Subscriptions and collections |
| --- | --- |
| [![Members directory](site/assets/members.webp)](site/assets/members.webp) | [![Memberships directory](site/assets/memberships.webp)](site/assets/memberships.webp) |
| [![Trainer directory](site/assets/trainers.webp)](site/assets/trainers.webp) | [![Payments ledger](site/assets/payments.webp)](site/assets/payments.webp) |
| [![Plan catalog](site/assets/plans.webp)](site/assets/plans.webp) | [![Business reports](site/assets/reports.webp)](site/assets/reports.webp) |
| [![Payment receipt details](site/assets/receipt-details.webp)](site/assets/receipt-details.webp) | [![Operations attendance](docs/screenshots/operations-attendance.webp)](docs/screenshots/operations-attendance.webp) |
| [![Workspace settings](site/assets/workspace-settings.webp)](site/assets/workspace-settings.webp) | [![Workspace backups](site/assets/workspace-backups.webp)](site/assets/workspace-backups.webp) |

<details>
<summary>View the native walkthrough and operational details</summary>

<picture>
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/screenshots/operations-attendance.webp">
  <img src="site/assets/workflow.webp" width="820" alt="Native Demo workflow showing the directory, business reports, attendance and trainer schedules" loading="lazy">
</picture>

[Open the native workflow preview](site/assets/workflow.webp) · [Workspace backups](site/assets/workspace-backups.webp) · [Monthly collections](site/assets/revenue-month.webp) · [Activity history](site/assets/activity-history.webp) · [Subscription form](site/assets/subscription-form.webp) · [Daily schedule](site/assets/daily-schedule.webp) · [Workspace settings](site/assets/workspace-settings.webp)

</details>

<h2 id="system-design">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/chapters/chapter-03-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/chapters/chapter-03.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/chapters/chapter-03-mobile.svg">
  <img src="docs/readme/chapters/chapter-03.svg" width="100%" loading="lazy" alt="03 / System design">
</picture>
</h2>

<a href="docs/readme/system/architecture.svg">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/system/architecture-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/system/architecture.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/system/architecture-mobile.svg">
  <img src="docs/readme/system/architecture.svg" width="100%" loading="lazy" alt="System architecture. Native launcher starts the bundled Java 21 runtime and JavaFX UI. Domain services validate operations before writing through the local file store to separate Demo and Live saves.">
</picture>
</a>

JavaFX views call local domain services for trainer capacity, membership and fee validation. The local store persists records and workspace preferences inside transactional **SQLite Schema v4** databases (`demo.db` and `gym.db`), preserves per-transaction historical currencies, immutable receipt issuance snapshots, monotonic receipt sequences, and custom receipt logos, maintains SHA-256 verified rolling and manual backups in OS-native directories (`%LOCALAPPDATA%\GymStack\data` on Windows, `~/Library/Application Support/GymStack/data` on macOS, and `$XDG_DATA_HOME/GymStack/data` or `~/.local/share/GymStack/data` on Linux), and archives migrated legacy `.ser` files safely into `legacy/`.

<a href="docs/readme/system/technology.svg">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/system/technology-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/system/technology.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/system/technology-mobile.svg">
  <img src="docs/readme/system/technology.svg" width="100%" loading="lazy" alt="Technology composition. Desktop uses Java 21, JavaFX and JNA; build and delivery use Maven Wrapper, jpackage CI and GitHub Actions; the showcase uses JavaScript, GitHub Pages and Playwright.">
</picture>
</a>

<h2 id="install-and-setup">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/chapters/chapter-04-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/chapters/chapter-04.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/chapters/chapter-04-mobile.svg">
  <img src="docs/readme/chapters/chapter-04.svg" width="100%" loading="lazy" alt="04 / Install &amp; setup">
</picture>
</h2>

<a href="docs/readme/system/capabilities.svg">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/system/capabilities-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/system/capabilities.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/system/capabilities-mobile.svg">
  <img src="docs/readme/system/capabilities.svg" width="100%" loading="lazy" alt="GymStack capabilities. Manage members, trainers, plans and subscriptions; review schedules, collections and renewals; record fees and keep Demo and Live data locally.">
</picture>
</a>

<a href="docs/readme/system/installation.svg">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/system/installation-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/system/installation.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/system/installation-mobile.svg">
  <img src="docs/readme/system/installation.svg" width="100%" loading="lazy" alt="Cross-platform installation. Download the package for Windows, macOS or Linux, verify SHA-256, install or extract, then open GymStack.">
</picture>
</a>

1. Choose your platform package from the [latest release](https://github.com/Taha-67/GymStack/releases/latest) or the [product download selector](https://taha-67.github.io/GymStack/#download) and verify its matching `.sha256` file.

| Platform &amp; Arch | Distribution | Verified Environment | Minimum / Untested Bounds &amp; Signing |
| --- | --- | --- | --- |
| **Windows x64** | [GymStack-Local-Setup.zip](https://github.com/Taha-67/GymStack/releases/download/v2.0.0/GymStack-Local-Setup.zip) · [SHA-256](https://github.com/Taha-67/GymStack/releases/download/v2.0.0/GymStack-Local-Setup.zip.sha256) | **Physical Windows 11 x64 + CI** (`windows-latest`) | Windows 10 untested min; unsigned EXE (SmartScreen prompt) |
| **macOS Silicon (arm64)** | [GymStack-2.0.0-macos-arm64.dmg](https://github.com/Taha-67/GymStack/releases/download/v2.0.0/GymStack-2.0.0-macos-arm64.dmg) · [SHA-256](https://github.com/Taha-67/GymStack/releases/download/v2.0.0/GymStack-2.0.0-macos-arm64.dmg.sha256) | **CI VM only** (`macos-latest`, **no physical Mac**) | macOS 11+ untested min; ad-hoc signed, use **System Settings → Privacy &amp; Security → Open Anyway** |
| **macOS Intel (x64)** | [GymStack-2.0.0-macos-x64.dmg](https://github.com/Taha-67/GymStack/releases/download/v2.0.0/GymStack-2.0.0-macos-x64.dmg) · [SHA-256](https://github.com/Taha-67/GymStack/releases/download/v2.0.0/GymStack-2.0.0-macos-x64.dmg.sha256) | **CI VM only** (`macos-15-intel`, **no physical Mac**) | macOS 11+ untested min; ad-hoc signed, use **System Settings → Privacy &amp; Security → Open Anyway** |
| **Linux x64** | [tar.gz](https://github.com/Taha-67/GymStack/releases/download/v2.0.0/GymStack-2.0.0-linux-x64.tar.gz) · [deb](https://github.com/Taha-67/GymStack/releases/download/v2.0.0/GymStack-2.0.0-linux-x64.deb) · [SHA-256](https://github.com/Taha-67/GymStack/releases/download/v2.0.0/GymStack-2.0.0-linux-x64.tar.gz.sha256) | **CI Xvfb only** (`ubuntu-22.04`, **no physical Linux**) | Built on Ubuntu 22.04 LTS; Ubuntu 24.04 / Debian 12 / other distros untested |
| **Linux ARM64** | [tar.gz](https://github.com/Taha-67/GymStack/releases/download/v2.0.0/GymStack-2.0.0-linux-arm64.tar.gz) · [deb](https://github.com/Taha-67/GymStack/releases/download/v2.0.0/GymStack-2.0.0-linux-arm64.deb) · [SHA-256](https://github.com/Taha-67/GymStack/releases/download/v2.0.0/GymStack-2.0.0-linux-arm64.tar.gz.sha256) | **CI Xvfb only** (`ubuntu-24.04-arm`, **no physical Linux**) | Requires glibc 2.38+ (`OpenJFX 21` aarch64); other ARM64 distros untested |

2. Open **Workspace** inside GymStack at any time to switch between fictional **Demo** data and operational **Live** records, or open **Backups &amp; restore…** to take manual SHA-256 snapshots, export copies to another drive, and recover safely. Live workspaces support Owner/Front-desk/Trainer staff accounts with service-layer authorization, 30-minute idle session expiration, Windows NTFS owner-only DACLs / POSIX (`0700`/`0600`) file permissions, and ChaCha20-Poly1305 Live SQLite encryption wrapped with Windows DPAPI or workspace passphrases plus a 160-bit Recovery Key (see [Security &amp; privacy](docs/SECURITY_AND_PRIVACY.md)). Native Windows ARM64 builds are not published because OpenJFX 21 lacks Windows ARM64 upstream artifacts. See the [installation guide](INSTALL.md) for OS-specific steps, data directories and troubleshooting.

<h2 id="project-documentation">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/chapters/chapter-05-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/chapters/chapter-05.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/chapters/chapter-05-mobile.svg">
  <img src="docs/readme/chapters/chapter-05.svg" width="100%" loading="lazy" alt="05 / Project documentation">
</picture>
</h2>

<a href="docs/readme/system/documentation.svg">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/system/documentation-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/system/documentation.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/system/documentation-mobile.svg">
  <img src="docs/readme/system/documentation.svg" width="100%" loading="lazy" alt="Project documentation covers installation, desktop design, release verification and visual provenance.">
</picture>
</a>

[Installation guide](INSTALL.md) · [Design notes](DESIGN.md) · [Security &amp; privacy](docs/SECURITY_AND_PRIVACY.md) · [v2.0.0 release notes](docs/releases/v2.0.0.md) · [v1.7.0 release notes](docs/releases/v1.7.0.md) · [Cross-platform readiness](docs/CROSS_PLATFORM_AND_COMMERCIAL_READINESS.md) · [Third-party notices and visual provenance](licenses/README.md)

<details>
<summary>Build and verify locally</summary>

Use a Java 21 JDK on Windows (`launch.cmd`) or macOS / Linux (`./launch.sh`). The Maven Wrapper resolves dependencies for developer builds.

```powershell
# Windows
.\mvnw.cmd verify
.\mvnw.cmd '-Dgymstack.desktopTest=true' verify
.\scripts\package-local-setup.ps1
```

```sh
# macOS / Linux
./mvnw verify
./mvnw -Dgymstack.desktopTest=true verify
./scripts/package-unix.sh
```

The product site and browser demo tests use Node.js 22.12 or later and Chromium.

```sh
npm --prefix tests/browser ci
npm exec --prefix tests/browser -- playwright install chromium
npm --prefix tests/browser test
```

[Cross-platform CI workflow](https://github.com/Taha-67/GymStack/actions/workflows/cross-platform.yml) · [Visual asset source](docs/readme/ASSETS.md)

</details>

The repository currently has no project-wide license. The notices provide terms and attribution for bundled third-party software, fonts and visual assets.

<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/brand/footer-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/brand/footer.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/brand/footer-mobile.svg">
  <img src="docs/readme/brand/footer.svg" width="100%" loading="lazy" alt="GymStack. The gym, in view.">
</picture>

[Product website](https://taha-67.github.io/GymStack/) · [Interactive demo](https://taha-67.github.io/GymStack/demo/) · [Latest release](https://github.com/Taha-67/GymStack/releases/latest)
