# Security

## Reporting a vulnerability

Please report security problems privately, not in a public issue:

- through [GitHub's private vulnerability reporting](https://github.com/Lin8x/FluidLauncher/security/advisories/new), or
- by email to **lin8x.github@gmail.com**. You can encrypt it to the release key below.

Say what you found, how to reproduce it, and paste Settings, Help and about, Copy diagnostics.
You'll get an answer within a week. Fixes go into a new release, with credit if you'd like it.
Only the latest release gets fixes.

## Official keys

- OpenPGP release key, in [docs/release-key.asc](docs/release-key.asc). Fingerprint:

  ```
  6FFB 9853 9601 413C CD84  5977 952B 2D4F 5896 29D9
  ```

- Android signing certificate, SHA-256:

  ```
  EA:49:6B:F4:C6:DC:11:5E:2E:8F:8E:D4:33:B0:A6:B3:58:D7:AD:E1:B1:E6:10:D8:B6:8E:4A:B6:57:C6:1C:85
  ```

How to check a download: [docs/verify.md](docs/verify.md). No key has been retired so far.

## What protects you, and what doesn't

- **Updates** install only if the APK matches the release's checksums, is signed with the official
  certificate and is newer. Android then asks you, and checks the signature again.
- **PINs** are kept as PBKDF2-HMAC-SHA256 with 310,000 rounds and a random salt. Wrong tries make
  you wait longer each time. The files are in the app's private storage.
- **App locks are a curtain, not a vault.** They stop someone who borrows your unlocked phone. Someone
  with a debugging cable, another launcher or access to Android's settings can get around them.
- **Decoy mode** hides your other home screen from a glance. It can't hide that the app offers the
  feature, and Android's own settings still list every installed app.
- **Backups** can be encrypted with a password ([docs/encryption.md](docs/encryption.md)). PINs, locks
  and decoy mode are never in them.
- **Copying another home screen** uses Android's accessibility access, which could read any app. The
  service starts only right after you ask for it, reads only the launcher you chose, sends nothing
  anywhere and switches itself off ([Copier.kt](app/src/main/kotlin/io/github/lin8x/fluidlauncher/Copier.kt)).
- FluidLauncher has not been independently audited.
