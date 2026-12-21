# Logictory

Logictory is a desktop logic-circuit puzzle game and sandbox built with Java Swing. Place and connect logic gates on a canvas, then see the circuit simulation update as inputs change. Play the campaign, build your own levels, and share them online. The interface uses a pastel palette with light and dark modes.

## Features

- Pastel interface with a Light/Dark mode switch: use the ☾/☀ button on the main menu or Settings. The choice is saved
- Main menu: Campaign, Online Levels, Level Editor, Sandbox, Settings, Account, Exit
- Local campaign with 120 levels: 30 Basic, 30 Intermediate, 30 Combination, and 30 Challenges, each category in its own tab
- Levels unlock in order; clear a level to open the next one, and progress is saved locally
- Play each level on the circuit board and test it against the goal truth table
- Drag-and-drop circuit editing with input, output, NOT, AND, OR, NAND, NOR, XOR, and XNOR gates
- Multi-select, undo/redo, and copy/cut/paste editing
- File, Edit, View, and Help menus with persisted preferences
- Level editor: 1–8 inputs and 1–8 outputs with custom labels, and a free list of goal rows. The row count doesn't need to match the inputs, so you can test only the combinations you care about. Drafts save locally to `~/.logictory/levels`
- Per-level gate limits: cap how many of each gate a level allows (blank = no limit, 0 = not allowed, up to 99), for puzzles like "NAND only"
- Uploading a level requires a signed-in account and a clear-check. Solve your own level with **Test & Verify** first, and any later change to the pins or rows clears the verification. The solution is checked again when you upload
- Online Levels browser: search, preview the goal table, and play community levels. Authors can delete their own uploads
- In campaign and online levels, the input and output pins are fixed: they show their goal-table names and can be moved and wired, but not deleted, cut, copied or added (schematics pasted into a level drop their own inputs and outputs)
- Save selected gates as named schematics (from the Sandbox or a level's Schematics button), then browse or search saved and online schematics; copy a schematic to the clipboard
- Online tab seeded with example circuits (half/full adder, multiplexer, latch, NAND-only XOR) on first database setup
- Live circuit simulation and configurable wire styles
- Hold Space (or the middle mouse button) and drag to pan; wheel to zoom, plus fit-to-view
- Guest play without a database
- Optional MySQL-backed accounts and saved/community content

## Controls

Shortcuts use Ctrl, or Cmd on macOS.

| Action | Shortcut |
| --- | --- |
| Undo / Redo | Ctrl+Z / Ctrl+Y (or Ctrl+Shift+Z) |
| Cut / Copy / Paste | Ctrl+X / Ctrl+C / Ctrl+V |
| Select all | Ctrl+A |
| Delete selection | Delete or Backspace |
| Cancel current action | Esc |
| Save schematic / Open schematics | Ctrl+T / Ctrl+O |
| Zoom in / out | Ctrl+= / Ctrl+- or mouse wheel |
| Fit view | Ctrl+0 |
| Pan | Hold Space and drag, or drag with the middle mouse button |
| Preferences | Ctrl+, |
| Back to menu | Alt+Left |
| Exit | Ctrl+Q |

The full list is also in **Help → Controls & Shortcuts**.

## Requirements

- JDK 27
- Apache Maven
- MySQL, only if using database-backed features

## Build

Compile the sources into `target/classes`:

```sh
mvn compile
```

To build a JAR, run the command below. It also runs the test suite (add `-DskipTests` to skip it), and the `dependency:copy-dependencies` goal copies the runtime libraries (FlatLaf, MySQL Connector/J, jBCrypt) into `target/dependency`:

```sh
mvn package dependency:copy-dependencies -DincludeScope=runtime
```

This produces `target/logictory-1.0-SNAPSHOT.jar`. That JAR doesn't contain its dependencies, so run it with the copied libraries on the classpath:

```sh
# Linux / macOS
java -cp "target/logictory-1.0-SNAPSHOT.jar:target/dependency/*" com.logictory.Main

# Windows
java -cp "target\logictory-1.0-SNAPSHOT.jar;target\dependency\*" com.logictory.Main
```

To start over from a clean build, run `mvn clean`.

## Run

To compile and start the application in one step with Maven:

```sh
mvn compile exec:java -Dexec.mainClass=com.logictory.Main
```

The included `run.sh` runs the same command. To run the test suite:

```sh
mvn test
```

## Database configuration

At startup, Logictory attempts to connect to MySQL and create its schema. If the connection is unavailable, the application reports a warning and continues in guest mode. On the first run it also seeds a few example community schematics and two example online levels. Existing databases get a `solution_data` column added to `online_levels` automatically. Configure the connection with these environment variables:

| Variable | Default |
| --- | --- |
| `LOGICTORY_DB_URL` | `jdbc:mysql://localhost:3306/logictory?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true` |
| `LOGICTORY_DB_USER` | `root` |
| `LOGICTORY_DB_PASSWORD` | empty |

Set these variables in your shell before launching when your MySQL connection differs from the defaults. Avoid committing real credentials.

## Local data

Everything that doesn't need a database is stored under `~/.logictory`:

| Path | Contents |
| --- | --- |
| `preferences.properties` | Theme, wire style and other settings |
| `progress.properties` | Cleared campaign levels |
| `levels/` | Level editor drafts |
| `schematics/` | Locally saved schematics |

Delete this folder to reset the game to a fresh install.

## Project structure

```
src/main/java/com/logictory/
├── Main.java          entry point
├── auth/              MySQL connection, schema setup, accounts and sessions
├── game/              circuit model, gates, wires and the simulator
├── level/             levels, campaign catalog, goal checking, drafts, progress, online store
├── schematic/         schematic encoding and local/online storage
├── prefs/             user preferences
└── ui/                Swing screens, the circuit canvas (freeplay/), theming and shared widgets
```

Tests live in `src/test/java` and mirror the same packages.

## License

Released under the [MIT License](LICENSE).
