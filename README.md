# GymStack

<img src="docs/gymstack-logo.svg" width="44" height="44" alt="GymStack">

GymStack is a local Windows desktop app for managing gym members, trainers, subscriptions and payments. Keep operational records in **Live** and explore the workflow using fictional records in **Demo**.

## Download and run

Download `GymStack-Local-Setup.zip`, extract it, then open **`GymStack.exe`** in the extracted `GymStack` folder. The Windows x64 archive includes Java 21, JavaFX and the complete project source. [Releases](https://github.com/Taha-67/Gym-Management-System/releases) · [Installation and data storage](INSTALL.md)

## Workflows

| Screen | Tasks |
| --- | --- |
| Dashboard | Review fees collected, membership status, activity and upcoming renewals. Open unpaid subscriptions directly. |
| Members | Register and manage members, find their subscription and allocate trainers. |
| Trainers | Review capacity and rosters, manage staff records and allocate members. |
| Memberships and Plans | Set monthly, quarterly or annual plans, start or renew subscriptions, and filter expiring or unpaid terms. |
| Payments | Record fees, filter payment history and save text receipts. |

Press **Ctrl+K** to find a record, **Ctrl+F** to search the current list, **Enter** to open the selected row and **Shift+F10** for row actions. Use **Export** to save a text report of the active workspace.

![GymStack dashboard](docs/screenshots/dashboard.png)

[Members](docs/screenshots/members.png) · [Trainers](docs/screenshots/trainers.png) · [Memberships](docs/screenshots/memberships.png) · [Plans](docs/screenshots/plans.png) · [Payments](docs/screenshots/payments.png) · [Design notes](DESIGN.md)

## Developer build

Use Eclipse Temurin JDK 21. The Maven Wrapper downloads dependencies on the first build.

```powershell
.\mvnw.cmd -B verify
.\mvnw.cmd javafx:run
```

On an interactive Windows desktop, include the native workflow test and save scene captures.

```powershell
.\mvnw.cmd -B '-Dgymstack.desktopTest=true' '-Dgymstack.desktopScreenshots=true' verify
```

Run the packaging script from PowerShell on Windows x64 with Temurin JDK 21. It writes the ZIP and checksum into `dist`.

```powershell
.\scripts\package-local-setup.ps1
```

The developer launcher uses `data` in the project directory. The portable launcher uses `%LOCALAPPDATA%\GymStack\data`. Demo and Live are saved separately. Close the application before copying the data folder. [Third-party notices](licenses/README.md)
