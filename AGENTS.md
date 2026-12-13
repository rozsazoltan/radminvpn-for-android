# AGENTS.md — OpenRad Mobile (Android)

## Stack

Kotlin + Jetpack Compose (Material3) + Navigation Compose. Min SDK 26, target/compile 34, Java 17 toolchain. One `:app` module; the VPN engine is pure Kotlin in `engine/` (no JNI, no Android imports).

## Structure and where to change things

- `app/src/main/java/com/openrad/mobile/model/Models.kt` — UI snapshot, network view, settings.
- `engine/` — pure-Kotlin protocol engine: `Wire` (TLV), `Crypto` (CChannel/RSession/SH), `Protocol` (login, membership, network operations), `Tunnel` (envelopes, ARP, `L3Bridge`), `Transport` (framed peer channels), `Udp`, `Engine` (control, peers, RTT). Wire-format changes require a vector/test.
- `data/` — `VpnRepository` (interface), `EngineRepository` (real, via `vpn/EngineHost`), `AndroidStores`/`Codecs` (persistence), `PreferenceTransactions`. UI only talks to the interface.
- `ui/screens/` — exactly two destinations: `Connect`, `Settings`. Reusable components in `ui/components/`.
- `ui/OpenRadViewModel.kt` — root ViewModel; one repository per process.
- `vpn/OpenRadVpnService.kt` — foreground VpnService (`specialUse`): L3 TUN 26.0.0.0/8 MTU 1500 via `VpnService.Builder` + `ParcelFileDescriptor` read with `poll(2)`; engine sockets go through `protect()`. `vpn/EngineHost.kt` is the single owner of the engine in the process. Never open `/dev/net/tun` directly.
- `ui/theme/Theme.kt` — fixed palette (`BG #0D1219`, `SURFACE #141B25`, `RAISED #1A232F`, `BORDER #273341`, `TEXT #E6EDF4`, `MUTED #8D9DB0`, `MINT #62E2B5`, `BLUE #84A4FF`, `AMBER #F4BE64`, `RED #F8828F`). Do not invent a palette.
- `res/values*/strings.xml` — en/pt/ru/vi/zh. Every new string goes into all five files with identical keys and placeholders (enforced by `LocalizationTest`).

## Build / Test / Run

Run from the repository root:

```sh
./scripts/setup-android-sdk.sh     # once; installs cmdline-tools + platform-34 + build-tools
./scripts/build.sh                 # ./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest   # headless unit tests (required before PR)
./scripts/install-debug.sh         # adb install -r app-debug.apk
./gradlew :app:lintDebug           # lint (when available in CI)
```

- Do not commit `local.properties`, `*.jks`, `build/`, `.gradle/`, `.idea/`.
- JDK 17 is the supported toolchain for AGP 8.5.
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Kotlin/Compose style

- 4 spaces, `camelCase` functions/values, `PascalCase` types, no `!!` without justification; prefer `Result`/`StateFlow` over exceptions for network errors.
- Small, stateless-when-possible composables; state via `ViewModel` + `collectAsStateWithLifecycle()`. No `GlobalScope`.
- Strings always from `stringResource()`, never hardcoded. `"%1$s"` placeholders must be positional when multiple.
- No nested nav graphs; two fixed destinations.

## Behavioral contracts (do NOT relax)

- Retry attempts 1–10, base delay 1–30 s; settings are clamped in `AppSettings.normalized()`.
- Network name 1–255 chars, password 6–256, no control characters (`util/Format.kt`).
- A network without a password is joined as public; private passwords stay in zeroed `CharArray` memory and are never serialized.
- Private-name edits reconnect with the same identity.
- Adaptive retry counters stay in the engine and notification; the UI may present only status and the VPN address.
- The Android L3 bridge translates IPv4 only; no IPv6, no LAN broadcast routes.

## Tests

- Unit tests in `app/src/test/` (JUnit4, real org.json, coroutines-test): engine protocol with a synthetic SH server, `L3Bridge`, loopback peer channels, codecs, localization parity, preference transactions.
- Integration tests only use `127.0.0.1` and a test RSA key (`EngineConfig.modulus`); never contact the real service nor register identities in tests.
- No mandatory instrumented tests. Emulator testing only for visual changes (manual screenshot).
- Never touch the user's real VPN in tests.

## Security

- Identity/credentials: only in `EncryptedSharedPreferences` (Keystore, `data/AndroidStores.kt`); never in plain preferences or logs; the Keystore path fails closed. `allowBackup=false`.
- Passwords: zeroed `CharArray` after use, never persisted.
- Logs must exclude passwords, session keys, and payloads.

## Commits

Prefixes `feat:`, `fix:`, `docs:`, `chore:`. Describe observable behavior and validation (`:app:testDebugUnitTest`, `assembleDebug`). Screenshot for UI changes.
