# Ironline · Gym Management System

Ironline is a native Java desktop application for the **MAKAUT BCA Semester V Java practical (BCAC592)**. It manages gym memberships, trainer allocation, subscriptions and recorded fees in a local workspace.

## Run on Windows

1. Install **Eclipse Temurin JDK 21** for your machine. Set `JAVA_HOME` to the JDK folder or put its `bin` folder on `PATH`.
2. Clone or download and extract this repository. Open the extracted project folder.
3. Double-click **`launch.cmd`**. The first run needs internet access for Maven and its dependencies. The application can work offline once the dependencies are cached.

From PowerShell in the project folder:

```powershell
.\mvnw.cmd --version
.\mvnw.cmd -B verify
.\mvnw.cmd javafx:run
```

Use a Windows laptop with an interactive desktop to run the optional JavaFX integration check. It opens the application and uses test data in `target/desktop-checks/`.

```powershell
.\mvnw.cmd '-Dironline.desktopTest=true' '-Dironline.desktopScreenshots=true' verify
```

The project uses Java 21, JavaFX 21, JavaFX CSS, Apache Maven Wrapper and JUnit Jupiter. The Windows launcher uses the installed JDK. Once the first launch has downloaded dependencies, `.\mvnw.cmd -o javafx:run` explicitly runs offline. The Maven Wrapper’s license and notice are in `.mvn/wrapper/`.

## Screens

| Screen | What you can do |
| --- | --- |
| Dashboard | See member and trainer totals, active and expiring memberships, recorded revenue, six months of collections, recent activity and upcoming renewals. |
| Members | Register, view, edit and remove members. Search, sort and filter the directory, and change allocations. |
| Trainers | Add, edit and remove trainers, set capacity, view the roster and allocate members. |
| Memberships | Configure monthly, quarterly and annual plans. Start and renew subscriptions, see expiry dates and review fees. |
| Payments | Record a full fee once per subscription, filter receipts by payment method and save a text receipt. |

![Ironline dashboard with sample records](docs/screenshots/dashboard.png)

![Ironline members directory with sample records](docs/screenshots/members.png)

## Demonstrate the project

Ironline opens with 18 fictitious members, four trainers, three plans and sample payment history. The workspace menu in the sidebar lets you switch to an independent, initially empty **Live workspace** or choose **Reset demo records**. Resetting replaces demo edits only.

1. Register a test member in **Members** and allocate a trainer with room. Open the trainer’s **Roster** to see the assignment.
2. In **Memberships**, start a subscription on an existing plan. Select that term and use **Renew** to show how Ironline calculates the next start and expiry dates.
3. In **Payments**, record the original fee and choose its method. Select the receipt row and choose **Save receipt**. The dashboard then includes the new fee in its revenue.
4. Choose **Export records** at the top and save a UTF-8 text report. Open the file in Notepad to review members, trainer rosters, plans, dates, payment history and total revenue.
5. Close and reopen the application to show that the new records and workspace selection persist.

Use fictitious contact information for classroom demonstrations. Reports from the live workspace include the saved names and contact details.

## Local storage and project layout

The launcher runs from the project folder. Ironline keeps demo records in `data/demo.ser`, live records in `data/gym.ser`, and the current workspace in `data/workspace.txt`. Copy your own `data` folder while the application is closed to move records between laptops. The Java object store uses a format version, a restricted input filter, a single-instance folder lock and atomic replacement. If a file cannot be read, Ironline reports the error and preserves the file. The text export is for reading and is separate from the app’s storage format.

Amounts are recorded in Indian rupees using `BigDecimal`. A term ends the day before its calendar-month anniversary. A membership is **Expiring** through its final day once the expiry date is within seven days. Renewals preserve prior fees and begin after the latest term, or today if that term has ended.

| Path | Contains |
| --- | --- |
| `src/main/java/in/ironline/model` | Members, trainers, plans, memberships, payments and activity |
| `src/main/java/in/ironline/service` | Business rules, statistics, sample records and text reporting |
| `src/main/java/in/ironline/persistence` | Storage contract, Java serialization and locking |
| `src/main/java/in/ironline/ui` | The JavaFX application, screens and dialogs |
| `src/main/resources/in/ironline/ui` | JavaFX styles |
| `src/test/java` | Domain, storage and optional desktop integration checks |

- [Syllabus mapping and viva guide](SYLLABUS_MAPPING.md)
- [Design notes and references](DESIGN.md)
