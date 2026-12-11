<p align="center">
  <img src="branding/listify-logo.png" alt="Listify" width="320">
</p>

<p align="center">
  A desktop task manager with a built-in Pomodoro timer and a weekly workload view.<br>
  Built with Java 17, JavaFX and SQLite.
</p>

<p align="center">
  <a href="https://github.com/sumeyye-yetim/Listify/actions/workflows/ci.yml"><img src="https://github.com/sumeyye-yetim/Listify/actions/workflows/ci.yml/badge.svg" alt="CI"></a>
  <img src="https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white" alt="Java 17">
  <img src="https://img.shields.io/badge/JavaFX-21-4F46E5" alt="JavaFX 21">
  <img src="https://img.shields.io/badge/SQLite-003B57?logo=sqlite&logoColor=white" alt="SQLite">
  <img src="https://img.shields.io/badge/tests-JUnit%205-25A162?logo=junit5&logoColor=white" alt="JUnit 5">
  <img src="https://img.shields.io/badge/license-MIT-lightgrey" alt="MIT License">
</p>

---

![Tasks](docs/screenshots/tasks.png)

## Features

**Tasks**
- Create, edit, complete and delete tasks with a priority, a due date and time, and an estimated duration
- Filter by priority and date, sort by due date or priority, hide completed tasks
- Overdue tasks are highlighted, and a summary row shows totals at a glance
- Export the task list to CSV

**Pomodoro**
- Focus, short break and long break modes with adjustable durations
- A progress ring that changes colour with the mode
- Alarm with volume control and a silent mode
- Every completed focus session is saved and counted as focus time

**Workload**
- Weekly chart of estimated time or number of tasks per day
- Summary of the week: completed, pending, busiest day and focus time
- "Due today" and "Overdue" lists, and navigation between weeks

**Accounts**
- Multiple local users, each with their own tasks
- Passwords are hashed with PBKDF2 (HMAC-SHA256, 210,000 iterations) and a random salt
- All data stays on your computer in a local SQLite database (`~/.listify/listify.db`) that only your user account can read

## Security

- All SQL queries are parameterised, so user input never becomes part of a query
- Passwords are never stored in plain text; passwords from older versions are hashed automatically on start-up
- Every task update and delete checks that the task belongs to the signed-in user
- CSV export neutralises values that spreadsheet programs would run as formulas
- The data folder and database file are created with owner-only permissions (macOS and Linux)

## Screenshots

| Workload | Pomodoro |
|---|---|
| ![Workload](docs/screenshots/workload.png) | ![Pomodoro](docs/screenshots/pomodoro.png) |

| Sign in | New task |
|---|---|
| ![Sign in](docs/screenshots/login.png) | <img src="docs/screenshots/new-task.png" alt="New task" width="360"> |

## Download

Ready-to-run installers are on the **[Releases page](https://github.com/sumeyye-yetim/Listify/releases/latest)**. They include their own Java runtime, so nothing else needs to be installed.

| Platform | File |
|---|---|
| macOS (Apple Silicon: M1, M2, M3…) | `Listify-<version>-macos-arm64.dmg` |
| macOS (Intel) | `Listify-<version>-macos-intel.dmg` |
| Windows | `Listify-<version>-windows-x64.msi` |

`checksums.txt` lists the SHA-256 hash of every file.

> **The apps are not signed with a paid developer certificate**, so your system will warn you the first time you open them:
> - **macOS:** open the `.dmg`, drag Listify to Applications, then **right-click Listify → Open** and confirm. (On newer macOS versions: *System Settings → Privacy & Security → Open Anyway*.)
> - **Windows:** if SmartScreen shows "Windows protected your PC", click **More info → Run anyway**. On Turkish Windows the message is "Windows bilgisayarınızı korudu"; click **Daha fazla bilgi → Yine de çalıştır**.

## Getting started

**Requirements:** JDK 17 or newer and Maven. JavaFX is downloaded by Maven, so no separate installation is needed.

```bash
git clone https://github.com/sumeyye-yetim/Listify.git
cd Listify
mvn clean javafx:run
```

Create an account on the login screen and start adding tasks.

### Try it with sample data

```bash
./scripts/demo-data.sh
```

Sign in as **demo** / **listify-demo**. The script fills a separate demo database (`~/.listify/demo.db`) with a week of realistic tasks and focus sessions, dated relative to today, and opens Listify with it. Your own accounts and tasks are not touched.

### Run the tests

```bash
mvn test
```

The tests cover the task model, the database layer, password hashing and migration, access checks, CSV export, Pomodoro sessions and the main UI flows. They run against a temporary database and never touch your real data.

### Build a macOS app

```bash
./scripts/package-mac.sh
```

This creates `target/dist/Listify.app`, which bundles its own Java runtime, so it runs without Java installed.

## Project structure

```
src/main/java/com/mycompany/listify/
├── Task.java, Enums.java        # domain model
├── DatabaseManager.java         # SQLite access (users, tasks, focus sessions)
├── PasswordHasher.java          # PBKDF2 password hashing
├── SessionManager.java          # signed-in user
├── DemoData.java                # sample data for the demo account
└── ui/                          # JavaFX controllers (Login, Tasks, Pomodoro, Workload)
src/main/resources/.../ui/       # FXML views, styles.css, fonts, icons, alarm sound
src/test/java/                   # JUnit 5 tests
```

## Tech stack

- **Java 17**, **JavaFX 21** (FXML + CSS)
- **SQLite** via `sqlite-jdbc`
- **JUnit 5** for unit and UI flow tests
- **Maven** for building, `jpackage` for the macOS app
- [Inter](https://rsms.me/inter/) typeface (SIL Open Font License)

## License

Released under the [MIT License](LICENSE).
