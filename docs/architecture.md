# Architecture

One Android app in Kotlin with Jetpack Compose (foundation only, no component library). The approved mockup in
`mockups/launcher/` is the specification: its files have the same parts as the app.

| Part | Where | What |
|---|---|---|
| Rules | `core/` | No Android in here, all unit tested: settings and styles (`Rows`), animation engine (`Motion`), pages and grid (`Layout`), tidying up (`Tidy`), search, PINs, icon fitting (`Fit`), backups of other launchers (`OldBackup`), working out a grid from what `Copier` sees on another home screen (`Seen`), encryption (`Vault`), release checks (`Release`) |
| State | `Launcher`, `Store`, `Locks` | What is open and where things are, settings and pages on disk, locks and decoy mode |
| The phone | `Apps`, `Icons`, `IconPacks`, `Widgets`, `Badges`, `Walls`, `Paints`, `Film`, `Media`, `LiveWall`, `Weather`, `People`, `Perms`, `Watch`, `Updates`, `Backup` | One file for each thing Android is asked for |
| Layout | `Geo` | Every size on the home screen, worked out from the window's size. The only place that knows about phones, tablets and wide windows |
| Screens | `ui/` | They draw the state and send touches to it |

- **Settings are data.** One list in `core/Rows.kt` makes the settings pages, their search, the ready-made styles, "What you changed" and the settings code. Adding a setting is one line there, and reading it where it matters.
- **Animations are data too.** Each part of the app has a category in `core/Motion.kt` with its styles. Code asks `mv("folder")` how to move and `st("folder")` which style to draw. All springs run on one frame clock (`Ticker`), which stops when nothing moves.
- **Files** (private storage): `settings.json`, `home.json`, `memo.json`, `locks.json`, `dsettings.json` and `decoy.json` for decoy mode, `pics/`, `packs/`, `copies/`. Written to a temporary file first and then swapped.
- **Text** goes through `t("English text")`; see [translating.md](translating.md).
