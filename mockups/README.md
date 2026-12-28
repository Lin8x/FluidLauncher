# Mockups

Clickable pages that show how FluidLauncher should look, move and feel. A mockup is approved
before the matching real screens are built. All data in them is made up.

| Mockup | What it covers |
| --- | --- |
| `launcher/` | Home screen, folders, App Library, search, widgets, editing, settings, Animations studio and icon concepts |

Open `launcher/index.html` in a browser, or serve this folder:

```bash
python3 -m http.server --directory mockups --bind 127.0.0.1 8765
```

`launcher/mockup.json` records whether the mockup is approved and which real files it stands for.
`scripts/mockup-status.sh` lists which mockups are current and which are stale.

Interface glyphs come from [Lucide](https://lucide.dev) (ISC License).
