# GymStack · Gym Management System

<p align="left">
  <img src="docs/gymstack-logo.svg" width="48" height="48" alt="GymStack logo" />
</p>

**GymStack** is a native Java desktop application for the **MAKAUT BCA Semester V Java practical (BCAC592)**. It manages gym members, trainer capacity and allocation, subscriptions, renewals, and recorded fee receipts in an isolated local workspace.

## Run on Windows

1. Install **Eclipse Temurin JDK 21** for your machine. Set `JAVA_HOME` to the JDK folder or put its `bin` folder on `PATH`.
2. Clone or download and extract this repository. Open the extracted project folder.
3. Double-click **`launch.cmd`**. The first run needs internet access for Maven and its dependencies. The application works offline once dependencies are cached.

From PowerShell in the project folder:

```powershell
.\mvnw.cmd --version
.\mvnw.cmd -B verify
.\mvnw.cmd javafx:run
```

Use a Windows laptop with an interactive desktop to run the optional JavaFX integration and screenshot verification suite. It opens the real application across `1366×768`, `1920×1080`, and `960×620` using isolated temporary test data in `target/desktop-checks/`:

```powershell
.\mvnw.cmd '-Dgymstack.desktopTest=true' '-Dgymstack.desktopScreenshots=true' verify
```

The project uses Java 21, JavaFX 21, JavaFX CSS, bundled **Inter** typography (SIL OFL 1.1), Apache Maven Wrapper, and JUnit Jupiter. Once the first launch has downloaded dependencies, `.\mvnw.cmd -o javafx:run` explicitly runs offline. The Maven Wrapper’s license and notice are in `.mvn/wrapper/`.

## Screens & UX Highlights

| Screen | What you can do |
| --- | --- |
| **Dashboard** | View animated member, active plan, expiry, trainer load, and revenue KPIs (all clickable to jump directly to filtered views). Inspect the 6-month capsule fee collection chart, concentric member status ring gauge, clickable activity feed, and directly actionable upcoming renewals (**Pay** / **Renew**). |
| **Members** | Register, view, edit, and remove members. Search, filter by status, sort, double-click or right-click rows for contextual actions, and manage trainer allocations or subscriptions straight from the Member Profile dialog. |
| **Trainers** | Add, edit, and remove trainers, set capacity, see inline 5-segment load utilization bars, view assigned rosters, and allocate members directly. |
| **Memberships & Plans** | Configure monthly, quarterly, and annual plans. Start and renew subscriptions with live fee/expiry previews, track unpaid vs. paid terms, and filter expiring renewals. |
| **Payments** | Record a full fee once per subscription, filter receipts by payment method, inspect payment details, and save UTF-8 text receipts directly. |
| **Global Quick Search & Alerts** | Press `Ctrl+K` from any screen to jump directly to matching members, trainers, plans, or receipts; click the top-bar bell badge to inspect and renew expiring memberships immediately. |

![GymStack dashboard with sample records](docs/screenshots/dashboard.png)

![GymStack members directory](docs/screenshots/members.png)

![GymStack trainers load and roster](docs/screenshots/trainers.png)

![GymStack memberships and expiring filter](docs/screenshots/memberships.png)

![GymStack payment history](docs/screenshots/payments.png)

## Demonstrate the project

GymStack opens with 18 fictitious members, 4 trainers, 3 plans, and sample payment history in the **Demo workspace**. The workspace pill in the top bar lets you switch to an independent, initially empty **Live workspace** or choose **Reset demo records…**. Resetting replaces demo edits only.

1. Use the Dashboard quick actions or **Members** to register a test member and allocate a trainer with open capacity. Double-click the trainer or open **Roster** to verify the assignment.
2. In **Memberships**, start a subscription on an existing plan. Select that term (or use **Renew** directly from Upcoming Renewals / Member Profile) to verify automatic start and expiry date calculation.
3. In **Payments**, record the fee and choose its method. Open the receipt details or choose **Save receipt**, and verify the dashboard revenue and capsule bar chart update automatically.
4. Choose **Export** in the top bar to save a UTF-8 text report covering members, trainer rosters, plans, dates, payment history, and total revenue.
5. Close and reopen the application to confirm that new records and the active workspace persist across restarts.

Use fictitious contact information for classroom demonstrations. Reports from the live workspace include the saved names and contact details.

## Local storage and project layout

The launcher runs from the project folder. GymStack keeps demo records in `data/demo.ser`, live records in `data/gym.ser`, and the active workspace marker in `data/workspace.txt`. Copy your `data` folder while the application is closed to move records between machines. The Java object store uses a format version, a restricted `ObjectInputFilter` allowlist, a single-instance OS folder lock, and atomic file replacement. If a file cannot be read, GymStack reports the error and preserves the file.

Amounts are recorded in Indian rupees using `BigDecimal`. A term ends the day before its calendar-month anniversary. A membership is **Expiring** through its final day once the expiry date is within seven days. Renewals preserve prior fees and begin after the latest term, or today if that term has ended.

| Path | Contains |
| --- | --- |
| `src/main/java/in/ironline/model` | Members, trainers, plans, memberships, payments, and activity |
| `src/main/java/in/ironline/service` | Business rules, statistics, sample records, and text reporting |
| `src/main/java/in/ironline/persistence` | Storage contract, serialized object store, and directory locking |
| `src/main/java/in/ironline/ui` | JavaFX application, floating shell, dashboard charts, record tables, and dialogs |
| `src/main/resources/in/ironline/ui` | `gymstack.css` design tokens and bundled Inter fonts |
| `src/test/java` | Domain/persistence unit tests and desktop UI integration test |

- [Design system and motion notes](DESIGN.md)
- [Syllabus mapping and viva guide](SYLLABUS_MAPPING.md)
