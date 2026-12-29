# Encryption

## Backups with a password

A backup is a ZIP. With a password (on by default) it is wrapped like this, by
[`core/Vault.kt`](../app/src/main/kotlin/io/github/lin8x/fluidlauncher/core/Vault.kt):

| Bytes | What |
|---|---|
| 4 | `FLB` and the format version, 1 |
| 4 | PBKDF2 rounds, big-endian (600,000 now) |
| 16 | random salt |
| 7 | random start of every nonce |
| rest | pieces of 64 KB, each followed by a 16-byte tag |

- Key: PBKDF2-HMAC-SHA256 of the password, 256 bits, with a new salt for every file. A key is never used for two files.
- Cipher: AES-256-GCM. The nonce of a piece is the random start, the piece's number (4 bytes) and 1 for the last piece or 0.
  Pieces can't be changed, swapped, dropped or cut off without the backup refusing to open.
- The header is authenticated with every piece.

Why these: both are part of every Android version the app runs on, so no extra crypto code is shipped.
Argon2id would resist guessing better, but Android doesn't include it. Choose a long password.
A forgotten password can't be recovered.

## PINs

PINs are never stored, only PBKDF2-HMAC-SHA256 of them with 310,000 rounds and a random 16-byte salt.
Both PINs are always checked, so the time it takes doesn't show whether a second one exists.
After five wrong tries you wait 30 seconds, then twice as long each time, up to 15 minutes.

A 4-digit PIN has only 10,000 possibilities. Someone who can copy the app's private files can try them all.

## On the phone

Settings, pages and notes are in the app's private storage, protected by Android's app sandbox and the
phone's own storage encryption. The app adds no encryption of its own there. Nothing goes to Android's cloud backup.
