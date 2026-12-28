# RadminVPN for Android

<p align="center">
  <img src="docs/radmin-vpn-logo.png" alt="Radmin VPN logo" width="128">
</p>

<p align="center">
  <a href="https://github.com/rozsazoltan/radminvpn-for-android/releases/latest"><img src="https://img.shields.io/github/v/release/rozsazoltan/radminvpn-for-android?style=flat&label=release" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat&logo=android&logoColor=white" alt="Android 8.0 or later">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0--or--later-blue?style=flat" alt="AGPL-3.0-or-later"></a>
</p>

An unofficial Android client for Radmin VPN. It joins the phone to a Radmin VPN
network, assigns it a VPN address and lets it reach other devices on that
network, such as a web server running at home.

The app has two screens:

- **Connect**: connection status, the assigned VPN address, joined networks with
  their members and VPN addresses, and a form to join a network by name and
  optional password.
- **Settings**: device name (defaults to the phone name and stays editable),
  language, auto-connect, reconnect behaviour, relay-only mode, start after
  restart, update channel and PR test builds, the device identity and an About
  section.

It does not browse public networks, discover LAN peers, batch-join, keep
favorites or run RTT probes.

## Download

- **Obtainium**: add `https://github.com/rozsazoltan/radminvpn-for-android` as
  a source. Obtainium follows GitHub releases and offers each new version.
- **GitHub**: download the APK and `SHA256SUMS` from the
  [latest release](https://github.com/rozsazoltan/radminvpn-for-android/releases/latest).
  Run `sha256sum -c SHA256SUMS` in the download folder to verify the APK.
- **F-Droid**: not listed yet. The submission is pending in the [fdroiddata merge request !64691](https://gitlab.com/fdroid/fdroiddata/-/merge_requests/64691); the metadata draft is in [`fdroid/metadata/net.datarose.radminvpn.yml`](fdroid/metadata/net.datarose.radminvpn.yml).

<p>
  <a href="https://github.com/rozsazoltan/radminvpn-for-android"><img src="docs/badges/obtainium.svg" alt="Get it on Obtainium" width="196" height="56"></a>
  <a href="https://github.com/rozsazoltan/radminvpn-for-android/releases/latest"><img src="docs/badges/github.svg" alt="Direct APK on GitHub" width="196" height="56"></a>
  <a href="https://gitlab.com/fdroid/fdroiddata/-/merge_requests/64691"><img src="docs/badges/fdroid.svg" alt="Add repo on F-Droid" width="196" height="56"></a>
</p>

## Screenshots

<p align="center">
  <img src="docs/screenshots/connect.png" alt="Connect screen" width="240">
  <img src="docs/screenshots/settings.png" alt="Settings screen" width="240">
  <img src="docs/screenshots/connected.png" alt="Connected network with members" width="240">
</p>

Connect, Settings and a connected network. The connected screenshot uses sample
network data.

## Requirements

- Android 8.0 (API 26) or later on the phone.
- JDK 17. The repository pins `temurin-17.0.21.1+2` in `.mise.toml`.
- Android SDK with platform 34 and build-tools 34.0.0.
- Internet access on the first build.

## Build and test

With mise:

```sh
mise install
mise exec -- ./gradlew :app:testDebugUnitTest
mise exec -- ./gradlew :app:assembleDebug
mise exec -- ./gradlew :app:lintDebug
```

On Windows PowerShell:

```powershell
mise install
mise exec -- .\gradlew.bat :app:testDebugUnitTest
mise exec -- .\gradlew.bat :app:assembleDebug
```

Without mise, set `JAVA_HOME` to JDK 17 and run `./gradlew` directly.
`./scripts/setup-android-sdk.sh` installs the SDK on Linux and macOS; on Windows
use Android Studio or `sdkmanager` and set `ANDROID_HOME`. The debug APK is
written to `app/build/outputs/apk/debug/app-debug.apk`.

Gradle resolves the Android and Kotlin libraries from Google and Maven Central.
mise manages the JDK; it does not replace Gradle.

## Versioning and releases

F-Droid tracks only stable `vYYYY.M.PATCH` tags. Only stable releases update
`fdroid/metadata/net.datarose.radminvpn.yml`.

The patch starts at 0 each UTC month. The `prerelease` input numbers previews
of the next stable version, e.g. `v2026.12.10-1`, `v2026.12.10-2`, then
`v2026.12.10` when unchecked in the same month. Each APK uses the greater
of `YYYYMMPPP` and the previous `versionCode` plus one.
The current values are committed explicitly; Gradle does not read the clock.

Run the `release` workflow manually from `master`. It requires these repository
secrets:

- `RADMINVPN_KEYSTORE_BASE64`: base64-encoded JKS or PKCS12 keystore
- `RADMINVPN_KEYSTORE_PASSWORD`
- `RADMINVPN_KEY_ALIAS`
- `RADMINVPN_KEY_PASSWORD`

The workflow computes the next version, builds and signs the release APK, pushes
the version commit and `vVERSION` tag, publishes the GitHub release with the APK
and `SHA256SUMS`, then deletes its temporary workflow artifact. Set the optional
`prerelease` input to mark the GitHub release as a pre-release. The normal test
workflow does not upload artifacts.

### In-app updates and PR builds

Settings has an Updates section. Stable is the default and follows regular
GitHub releases. A muted Preview builds link opens a warning; confirming it
switches to the Prerelease channel, which also accepts GitHub pre-releases and
shows the PR test field. Switch to stable turns it off again. Update checks use
the GitHub API and open the release page in the browser; the app does not
download or install APKs itself and does not request the "install unknown apps"
permission. Install the APK through the browser, Obtainium or another updater.

To test a pull request, run the manual `pr-build` workflow on `master` with the
PR number. It builds the PR merge ref with `versionName = "0.0.0"` and no signing
secrets exposed to PR code, then a separate job signs the APK with the release
key, publishes it as the GitHub pre-release `pr-<number>` with `SHA256SUMS`,
comments the download link, checksum and run link on the PR, and deletes the
temporary workflow artifact. In the Prerelease channel, enter the PR number in
the Updates section to find that build and open its release page. PR builds
keep the PR's base `versionCode`; Android rejects installing a lower
`versionCode` over a newer build.

## Languages

The UI ships in fifteen languages. Each flag links to its Android string resources:

- [🇬🇧 English](https://github.com/rozsazoltan/radminvpn-for-android/blob/master/app/src/main/res/values/strings.xml)
- [🇩🇪 Deutsch](https://github.com/rozsazoltan/radminvpn-for-android/blob/master/app/src/main/res/values-de/strings.xml)
- [🇫🇷 Français](https://github.com/rozsazoltan/radminvpn-for-android/blob/master/app/src/main/res/values-fr/strings.xml)
- [🇭🇺 Magyar](https://github.com/rozsazoltan/radminvpn-for-android/blob/master/app/src/main/res/values-hu/strings.xml)
- [🇮🇹 Italiano](https://github.com/rozsazoltan/radminvpn-for-android/blob/master/app/src/main/res/values-it/strings.xml)
- [🇯🇵 日本語](https://github.com/rozsazoltan/radminvpn-for-android/blob/master/app/src/main/res/values-ja/strings.xml)
- [🇰🇷 한국어](https://github.com/rozsazoltan/radminvpn-for-android/blob/master/app/src/main/res/values-ko/strings.xml)
- [🇵🇱 Polski](https://github.com/rozsazoltan/radminvpn-for-android/blob/master/app/src/main/res/values-pl/strings.xml)
- [🇵🇹 Português](https://github.com/rozsazoltan/radminvpn-for-android/blob/master/app/src/main/res/values-pt/strings.xml)
- [🇷🇴 Română](https://github.com/rozsazoltan/radminvpn-for-android/blob/master/app/src/main/res/values-ro/strings.xml)
- [🇷🇺 Русский](https://github.com/rozsazoltan/radminvpn-for-android/blob/master/app/src/main/res/values-ru/strings.xml)
- [🇷🇸 Српски](https://github.com/rozsazoltan/radminvpn-for-android/blob/master/app/src/main/res/values-sr/strings.xml)
- [🇪🇸 Español](https://github.com/rozsazoltan/radminvpn-for-android/blob/master/app/src/main/res/values-es/strings.xml)
- [🇻🇳 Tiếng Việt](https://github.com/rozsazoltan/radminvpn-for-android/blob/master/app/src/main/res/values-vi/strings.xml)
- [🇨🇳 简体中文](https://github.com/rozsazoltan/radminvpn-for-android/blob/master/app/src/main/res/values-zh-rCN/strings.xml)

The selected language applies to screens, notifications and activity messages;
the system option follows Android. All locale string files must keep identical
keys and placeholders, enforced by `LocalizationTest`.

The VPN engine is pure Kotlin in
`app/src/main/java/net/datarose/radminvpn/engine/` and has no Android
dependencies. The identity credential is stored only in Keystore-backed
`EncryptedSharedPreferences`.

## Android limitations

Android provides an IP (L3) tunnel rather than Ethernet, so the app converts
IPv4 packets to Radmin frames in software. IPv6 and non-IP protocols are not
carried. Direct TCP and relay work on any connection; direct UDP is used on
Wi-Fi, while mobile data uses relay only.

## Disclaimer

This is an independent, unofficial project. It is not affiliated with,
endorsed by, sponsored by or supported by Radmin VPN or Famatech.

Radmin VPN and the Radmin VPN logo are trademarks of Famatech. This project
uses the name and logo only to identify the service the app connects to, so
users know which network they join. They do not imply endorsement or
partnership. The app is a wrapper: the VPN service, network and Radmin VPN
applications belong to Radmin VPN and Famatech.

The project is not intended to make a profit. It exists so an Android phone can
join a Radmin VPN network. All rights in the name, logo and service remain with
their owners.

## Licence and acknowledgements

RadminVPN for Android is free software under the
[GNU Affero General Public License v3.0 or later](LICENSE). The engine and
Android client derive from OpenRad under the MIT licence; the required copyright
and permission notice is in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Thanks to Radmin VPN (Famatech) for the service and for the official logo used
here to identify it.
