# Contributing to FluidLauncher

Bug reports, ideas, testing on your phone or tablet, translations and code are all welcome.

## Issues

For bugs, paste Settings, Help and about, Copy diagnostics. It has no app names or personal data.
Security problems go to [SECURITY.md](SECURITY.md), not public issues.

## Pull requests

Pull requests are reviewed and then merged locally into `main` by the maintainer, so yours is closed
rather than merged on GitHub. Your commits and authorship are kept. Keep them small, and say what you tested.

```bash
./scripts/setup.sh     # JDK 17, Android SDK, release tools
./scripts/doctor.sh    # checks everything and suggests fixes
./scripts/dev.sh       # build, install and open the debug app
./scripts/test.sh      # unit tests (--device adds the tests on a phone or emulator)
./scripts/lint.sh      # Android lint and script checks
```

How the code fits together: [docs/architecture.md](docs/architecture.md).

## Commits

- [Conventional Commits](https://www.conventionalcommits.org/). The changelog is made from them, so never edit `CHANGELOG.md`.
- Every commit on `main` should build and pass the tests.

## Rules of the project

- The default look and every default gesture stay as they are. New things are options.
- Icons never shake.
- No other product's name in the app, the code or the docs.
- No accounts, ads, analytics or crash reporting. The app goes online only for updates and the weather, and both can be turned off.
- Every screen works from a small phone to a wide PC window, by touch, keyboard and screen reader.
- New or reworked screens start as a mockup that's approved first ([mockups/README.md](mockups/README.md)).
- Ship only what works. Unfinished features stay out of the app.

By contributing you agree that your contribution is licensed under the [Apache License 2.0](LICENSE).
