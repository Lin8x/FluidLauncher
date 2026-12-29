# Building

You need JDK 17 and the Android SDK (`./scripts/setup.sh` installs both on Linux).

```bash
./scripts/build.sh            # debug APK
./scripts/build.sh release    # release APK, signed with your debug key
./scripts/test.sh             # unit tests
./scripts/test.sh --device    # and the whole app on a phone or emulator, at seven window sizes
```

`./gradlew assembleRelease -Pstore=true` leaves out the updater, for app stores that update apps themselves.

Your own build can't be updated by the in-app updater, because it isn't signed with the official key.
Uninstall it before installing an official release (save a backup first).
