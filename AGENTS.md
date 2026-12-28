# AGENTS.md — RadminVPN for Android

## Stack

Kotlin + Jetpack Compose (Material3) + Navigation Compose. Min SDK 26,
target/compile 34, Java 17 toolchain. One `:app` module. The VPN engine is pure
Kotlin in `engine/` with no JNI and no Android imports.

## Project layout

- `app/src/main/java/net/datarose/radminvpn/model/Models.kt`: UI snapshot,
  network view and settings.
- `engine/`: pure Kotlin protocol engine. `Wire` (TLV), `Crypto`
  (CChannel/RSession/SH), `Protocol` (login, membership, network operations),
  `Tunnel` (envelopes, ARP, `L3Bridge`), `Transport` (framed peer channels),
  `Udp` and `Engine` (control, peers, RTT). Engine events are typed in
  `EngineEvent.kt`; wire-format changes require a vector or test.
- `data/`: `VpnRepository` (interface), `EngineRepository` (real, through
  `vpn/EngineHost`), `AndroidStores`/`Codecs` (persistence) and
  `PreferenceTransactions`. The repository localizes `EngineEvent` messages for
  the activity list. The UI talks only to the interface.
- `update/`: `Updates.kt` (pure release parsing, CalVer comparison and checksum
  parsing) and `UpdateManager.kt` (GitHub API release checks only; it opens the
  release page in the browser and never downloads or installs APKs). Do not add
  `REQUEST_INSTALL_PACKAGES` or in-app package installation: Google Play Protect
  flags sideloaded apps that act as APK installers. The update channel is stored
  in `AppSettings.updateChannel`; stable is the default, enabling prerelease
  requires the warning dialog, and the PR test field is shown only on the
  prerelease channel.
- `util/`: validation in `Format.kt`; `Localization.kt` builds a context for the
  selected in-app language (including notifications and activity messages).
- `ui/screens/`: exactly two destinations, `Connect` and `Settings`. Reusable
  components live in `ui/components/`.
- `ui/AppViewModel.kt`: root ViewModel; one repository per process.
- `vpn/RadminVpnService.kt`: foreground `VpnService` (`specialUse`). It owns the
  L3 TUN (`26.0.0.0/8`, MTU 1500) built with `VpnService.Builder` and reads it
  through `ParcelFileDescriptor` with `poll(2)`. Engine sockets go through
  `protect()`. `vpn/EngineHost.kt` is the single process-wide owner of the
  engine. Never open `/dev/net/tun` directly.
- `ui/theme/Theme.kt`: fixed palette (`BG #0D1219`, `SURFACE #141B25`,
  `RAISED #1A232F`, `BORDER #273341`, `TEXT #E6EDF4`, `MUTED #8D9DB0`,
  `MINT #62E2B5`, `BLUE #84A4FF`, `AMBER #F4BE64`, `RED #F8828F`). Do not invent
  a palette.
- `res/values*/strings.xml`: en, pt, ru, vi and zh. Every new string goes into
  all five files with identical keys and placeholders, enforced by
  `LocalizationTest`.

## Build, test and run

The repository pins JDK 17 in `.mise.toml`. Run from the repository root:

```sh
mise install
mise exec -- ./gradlew :app:testDebugUnitTest
mise exec -- ./gradlew :app:assembleDebug
mise exec -- ./gradlew :app:lintDebug
```

On Windows PowerShell, replace `./gradlew` with `.\gradlew.bat`. The setup
script below installs the Android SDK on Linux and macOS; on Windows use Android
Studio or `sdkmanager` and set `ANDROID_HOME`.

```sh
./scripts/setup-android-sdk.sh     # once; installs cmdline-tools + platform-34 + build-tools
./scripts/build.sh                 # debug APK in app/build/outputs/apk/debug/
./scripts/install-debug.sh         # adb install -r app-debug.apk
```

Do not commit `local.properties`, `*.jks`, `build/`, `.gradle/` or `.idea/`.
JDK 17 is the supported toolchain for AGP 8.5. The debug APK is written to
`app/build/outputs/apk/debug/app-debug.apk`.

## Kotlin and Compose style

- Four spaces, `camelCase` functions and values, `PascalCase` types, no `!!`
  without a reason. Prefer `Result`/`StateFlow` over exceptions for network
  errors.
- Keep composables small and stateless when possible. State through a
  `ViewModel` and `collectAsStateWithLifecycle()`. No `GlobalScope`.
- Strings always come from `stringResource()`, never hardcoded. When there are
  multiple `"%1$s"` placeholders, make them positional.
- No nested navigation graphs; two fixed destinations.

## Behavioural contracts

- Retry attempts 1–10, base delay 1–30 s; settings are clamped in
  `AppSettings.normalized()`.
- Network name 1–255 characters, password 6–256, no control characters
  (`util/Format.kt`).
- A network without a password is joined as public. Private passwords stay in
  zeroed `CharArray` memory and are never serialized.
- Renaming the device reconnects with the same identity.
- Adaptive retry counters stay in the engine and the notification. The UI may
  show only status and the VPN address.
- The Android L3 bridge translates IPv4 only; no IPv6 and no LAN broadcast
  routes.

## Versioning and releases

- `versionName` is CalVer `YYYY.M.PATCH` with optional numbered preview suffix
  `-N`. `versionCode` is the greater of `YYYYMMPPP` and the previous code plus one.
- Bump both explicitly with `python3 scripts/bump-version.py` (UTC date; pass
  `--date YYYY-MM-DD` when testing). Never derive versions from the build clock.
- The manual `release` workflow on `master` bumps the version, builds a signed
  APK, commits the bump, tags it, publishes the GitHub release, and deletes its
  temporary workflow artifact. It requires the `RADMINVPN_*` signing secrets. The
  optional `prerelease` input marks the release as a GitHub pre-release. The
  workflow updates the F-Droid metadata draft only for stable releases before
  committing the release bump.
- The manual `pr-build` workflow on `master` takes a PR number, builds
  `refs/pull/<n>/merge` with `versionName = "0.0.0"` in a job without secrets,
  then signs and publishes it from the trusted master checkout as the GitHub
  pre-release `pr-<n>` with `SHA256SUMS`, comments on the PR, and deletes the
  temporary workflow artifact. Never expose signing secrets to a checkout of PR
  code.
- The normal test workflow uploads no artifacts.

## Tests

- Unit tests in `app/src/test/` use JUnit4, real `org.json` and
  coroutines-test. They cover the engine protocol with a synthetic SH server,
  `L3Bridge`, loopback peer channels, codecs, localization parity and
  preference transactions. `LocalizationTest` checks strings and plurals across
  all five locales, including placeholders.
- Integration tests use only `127.0.0.1` and a test RSA key
  (`EngineConfig.modulus`). They never contact the real service or register
  identities.
- Instrumented tests are optional. Use an emulator and a screenshot only for
  visual changes.
- Never touch the user's real VPN in tests.

## Security

- Identity and credentials live only in `EncryptedSharedPreferences` (Keystore,
  `data/AndroidStores.kt`), never in plain preferences or logs. The Keystore
  path fails closed. `allowBackup=false`.
- Zero `CharArray` passwords after use and never persist them.
- Logs must exclude passwords, session keys and payloads.

## Commits

Use `feat:`, `fix:`, `docs:` or `chore:` prefixes. Describe observable
behaviour and validation (`:app:testDebugUnitTest`, `assembleDebug`). Include a
screenshot for UI changes.
