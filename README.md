<h1>
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/brand/hero-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/brand/hero.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/brand/hero-mobile.svg">
  <img src="docs/readme/brand/hero.svg" width="100%" alt="GymStack. The gym, in view. Members, renewals and collections on one Windows workstation.">
</picture>
</h1>

<p align="center">
  <a href="https://github.com/Taha-67/Gym-Management-System/releases/latest/download/GymStack-Local-Setup.zip"><img src="docs/readme/links/download.svg" width="146" alt="Download GymStack for Windows x64"></a>
  <a href="https://taha-67.github.io/Gym-Management-System/"><img src="docs/readme/links/website.svg" width="146" alt="Product website"></a>
  <a href="https://taha-67.github.io/Gym-Management-System/demo/"><img src="docs/readme/links/demo.svg" width="146" alt="Interactive browser demo"></a>
  <a href="https://github.com/Taha-67/Gym-Management-System/releases/latest"><img src="docs/readme/links/release.svg" width="146" alt="Latest release"></a>
  <a href="INSTALL.md"><img src="docs/readme/links/install.svg" width="146" alt="Installation guide"></a>
</p>

GymStack is a local Windows desktop application for single-branch gyms. The JavaFX application stores records on the workstation. The interactive browser demo runs representative workflows with fictional, browser-local data.

[Gym operations](#gym-operations) · [Native gallery](#native-gallery) · [System design](#system-design) · [Install on Windows](#install-on-windows) · [Project documentation](#project-documentation)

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

A fee can be recorded as cash, UPI, card or bank transfer. GymStack records the selected method locally. Receipts can be saved as text.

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
  <img src="docs/readme/panels/settings.svg" width="100%" loading="lazy" alt="Gym settings. Save gym profile details, business hours, the default payment method and renewal notification preferences per workspace.">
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
  <img src="docs/readme/panels/exports.svg" width="100%" loading="lazy" alt="Local persistence and exports. Saved records reopen from local storage. Export the workspace or save an individual receipt as text.">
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

<sub>Native JavaFX application · Shared page banner · Fictional Demo workspace</sub>

| People and plans | Subscriptions and collections |
| --- | --- |
| [![Members directory](site/assets/members.webp)](site/assets/members.webp) | [![Memberships directory](site/assets/memberships.webp)](site/assets/memberships.webp) |
| [![Trainer directory](site/assets/trainers.webp)](site/assets/trainers.webp) | [![Payments ledger](site/assets/payments.webp)](site/assets/payments.webp) |
| [![Plan catalog](site/assets/plans.webp)](site/assets/plans.webp) | [![Payment receipt details](site/assets/receipt-details.webp)](site/assets/receipt-details.webp) |

<details>
<summary>View the native walkthrough and operational details</summary>

<picture>
  <source media="(prefers-reduced-motion: reduce)" srcset="site/assets/revenue-month.webp">
  <img src="site/assets/workflow.webp" width="820" alt="Native workflow showing navigation, revenue period selection and monthly drill-down" loading="lazy">
</picture>

[Watch the native workflow recording](docs/final-desktop/interaction.mp4) · [Monthly collections](site/assets/revenue-month.webp) · [Activity history](site/assets/activity-history.webp) · [Subscription form](site/assets/subscription-form.webp) · [Daily schedule](site/assets/daily-schedule.webp) · [Workspace settings](site/assets/workspace-settings.webp)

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
  <img src="docs/readme/system/architecture.svg" width="100%" loading="lazy" alt="System architecture. GymStack.exe starts the bundled Java 21 runtime and JavaFX UI. Domain services validate operations before writing through the local file store to separate Demo and Live saves.">
</picture>
</a>

JavaFX views call local domain services for trainer capacity, membership and fee validation. The file store validates data, locks the active directory and stages replacements atomically. Each workspace has independent preferences. The portable launcher uses `%LOCALAPPDATA%\GymStack\data` for local saves, preferences and window state.

<a href="docs/readme/system/technology.svg">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/system/technology-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/system/technology.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/system/technology-mobile.svg">
  <img src="docs/readme/system/technology.svg" width="100%" loading="lazy" alt="Technology composition. Desktop uses Java 21, JavaFX and JNA; build and delivery use Maven Wrapper, PowerShell and GitHub Actions; the showcase uses JavaScript, GitHub Pages and Playwright.">
</picture>
</a>

<h2 id="install-on-windows">
<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/chapters/chapter-04-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/chapters/chapter-04.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/chapters/chapter-04-mobile.svg">
  <img src="docs/readme/chapters/chapter-04.svg" width="100%" loading="lazy" alt="04 / Install on Windows">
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
  <img src="docs/readme/system/installation.svg" width="100%" loading="lazy" alt="Portable Windows installation. Download the ZIP, verify SHA-256, extract the complete folder, then open GymStack.exe.">
</picture>
</a>

1. Download [GymStack-Local-Setup.zip](https://github.com/Taha-67/Gym-Management-System/releases/latest/download/GymStack-Local-Setup.zip). Compare its SHA-256 against the [published checksum](https://github.com/Taha-67/Gym-Management-System/releases/latest/download/GymStack-Local-Setup.zip.sha256).
2. Extract the complete ZIP and open **GymStack.exe** from the extracted **GymStack** folder.
3. Open **Workspace** to switch between Demo and Live.

The portable package targets Windows 11 x64 and includes Java 21 and JavaFX. Ordinary operation and exports run locally. See the [installation guide](INSTALL.md) for requirements, storage and troubleshooting.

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

[Installation guide](INSTALL.md) · [Design notes](DESIGN.md) · [v1.1.1 release notes](docs/releases/v1.1.1.md) · [v1.1.0 verification](docs/releases/v1.1.0-verification.md) · [Third-party notices and visual provenance](licenses/README.md)

<details>
<summary>Build and verify locally</summary>

Use a Java 21 JDK on Windows. Run `launch.cmd` to start the project. The Maven Wrapper resolves dependencies for developer builds.

```powershell
.\mvnw.cmd verify
.\mvnw.cmd '-Dgymstack.desktopTest=true' verify
.\scripts\package-local-setup.ps1
```

The product site and browser demo tests use Node.js 22.12 or later and Chromium.

```sh
npm --prefix tests/browser ci
npm exec --prefix tests/browser -- playwright install chromium
npm --prefix tests/browser test
```

[Windows build workflow](https://github.com/Taha-67/Gym-Management-System/actions/workflows/windows.yml) · [Visual asset source](docs/readme/ASSETS.md)

</details>

The repository currently has no project-wide license. The notices provide terms and attribution for bundled third-party software, fonts and visual assets.

<picture>
  <source media="(prefers-reduced-motion: reduce) and (max-width: 700px)" srcset="docs/readme/still/brand/footer-mobile.svg">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/readme/still/brand/footer.svg">
  <source media="(max-width: 700px)" srcset="docs/readme/brand/footer-mobile.svg">
  <img src="docs/readme/brand/footer.svg" width="100%" loading="lazy" alt="GymStack. The gym, in view.">
</picture>

[Product website](https://taha-67.github.io/Gym-Management-System/) · [Interactive demo](https://taha-67.github.io/Gym-Management-System/demo/) · [Latest release](https://github.com/Taha-67/Gym-Management-System/releases/latest)
