# Verifying downloads

Each release has:

- `SHA256SUMS`: the SHA-256 checksum of every other file in the release
- `SHA256SUMS.asc`: a signature of `SHA256SUMS` made with the FluidLauncher release key
- an APK signed with FluidLauncher's Android certificate, which never changes

Checking the signature proves `SHA256SUMS` came from FluidLauncher; checking the checksums proves
your files are the ones it lists; checking the APK certificate proves who signed the app.

## The official keys

**Release key** (OpenPGP, Ed25519): `FluidLauncher Releases <lin8x.github@gmail.com>`

```
6FFB 9853 9601 413C CD84  5977 952B 2D4F 5896 29D9
```

The public key is [release-key.asc](release-key.asc) in this repository and on
[keys.openpgp.org](https://keys.openpgp.org/search?q=6FFB98539601413CCD845977952B2D4F589629D9).

**APK signing certificate** (SHA-256):

```
EA:49:6B:F4:C6:DC:11:5E:2E:8F:8E:D4:33:B0:A6:B3:58:D7:AD:E1:B1:E6:10:D8:B6:8E:4A:B6:57:C6:1C:85
```

These are also in [SECURITY.md](../SECURITY.md), the README, and FluidLauncher's About screen.

## On a computer

Put the files you downloaded, `SHA256SUMS` and `SHA256SUMS.asc` in one folder, and open a terminal
there.

1. Import the release key (from the repository, or from keys.openpgp.org):

   ```sh
   curl -fsSLO https://raw.githubusercontent.com/Lin8x/FluidLauncher/main/docs/release-key.asc
   gpg --import release-key.asc
   ```

   or

   ```sh
   gpg --keyserver hkps://keys.openpgp.org --recv-keys 6FFB98539601413CCD845977952B2D4F589629D9
   ```

2. Check the fingerprint. It must match the one above exactly:

   ```sh
   gpg --fingerprint "FluidLauncher Releases"
   ```

3. Check the signature. Look for `Good signature from "FluidLauncher Releases <lin8x.github@gmail.com>"`
   and the same fingerprint. (A warning that the key "is not certified with a trusted signature"
   is normal; the fingerprint check in step 2 is what counts.)

   ```sh
   gpg --verify SHA256SUMS.asc SHA256SUMS
   ```

4. Check your files. Each one you downloaded must say `OK`:

   ```sh
   sha256sum -c --ignore-missing SHA256SUMS
   ```

   Without `sha256sum`: `shasum -a 256 -c --ignore-missing SHA256SUMS`.

5. Check the APK's signing certificate with `apksigner` (in the Android SDK's `build-tools`):

   ```sh
   apksigner verify --print-certs FluidLauncher.apk
   ```

   The line `Signer #1 certificate SHA-256 digest:` must show the certificate above (apksigner
   prints it in lowercase without colons:
   `ea496bf4c6dc115e2e8f8ed433b0a6b358d7ade1b1e610d8b68e4ab657c61c85`).

If any step fails, don't install the file, and please [tell us](../SECURITY.md).

With a clone of the repository, `./scripts/verify.sh <file or folder>` does all of this, and
`./scripts/verify.sh --release v0.1.0` downloads a release and checks it.

## On the phone

- **FluidLauncher itself:** Settings, Help and about shows "Signed with the official key", or "Not an official build".
- **Updates** from inside FluidLauncher are checked automatically: the APK's SHA-256 against
  `SHA256SUMS` and its certificate against the official one, before Android's installer sees it.

## If a key ever changes (rotation)

The keys are meant to last. If one ever has to change (for example if it were lost or leaked):

- the new OpenPGP key is signed by the old one, so you can check the hand-over
- a notice signed with the old key (and the new one) is published in the release notes and in
  this repository
- the old fingerprint stays listed here and in SECURITY.md, marked as retired, with the date
- if the key was compromised, its revocation certificate is published, and the notice says which
  releases are affected

The Android certificate is even harder to change, because Android only updates an app with the same
signature. A change would use Android's APK Signature Scheme v3 key rotation, so installed copies
keep updating, and would be announced the same way.

No key has been retired so far.
