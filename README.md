# RadminVPN for Android

Unofficial Android client that puts this phone on a Radmin VPN network so it
gets its own VPN address and can reach devices on that network, such as a local
web server running at home.

The app keeps the protocol engine and the Android `VpnService`; the interface is
limited to two screens:

- **Connect** — connection status, the assigned VPN address, joined networks,
  and one form to join a network by name and optional password.
- **Settings** - device name (defaults to the phone's own name and stays
  editable), language, auto-connect, reconnect behaviour, relay-only mode, and
  the private device identity.

LAN discovery/broadcast fan-out, public network browsing, batch auto-join,
favorites, peer lists, RTT probes and stealth blocking are intentionally not
part of this client.

## Build and test

Prerequisites: JDK 17 and internet access on the first run.

```sh
./scripts/setup-android-sdk.sh     # once; installs platform-34 and build-tools
./gradlew :app:testDebugUnitTest   # headless unit tests
./scripts/build.sh                 # debug APK in app/build/outputs/apk/debug/
```

The VPN engine is pure Kotlin in `app/src/main/java/com/rozsazoltan/radminvpn/engine/`
and has no Android dependencies. Identity credentials live only in
Keystore-backed `EncryptedSharedPreferences`.

## Android limitations

Android offers an IP (L3) tunnel instead of Ethernet, so the app translates IPv4
to Radmin peers in software. IPv6 and non-IP protocols are not carried. Direct
TCP and relay are supported; direct UDP is used on Wi-Fi, while mobile data is
relay-only.

## Licence and attribution

RadminVPN for Android is free software under the
[GNU Affero General Public License v3.0 or later](LICENSE). The imported engine
and Android client were originally published under the MIT licence; that notice
is preserved in [LICENSE-MIT](LICENSE-MIT), and contributor credits are in
[CREDITS.md](CREDITS.md).

This is an unofficial community project, not affiliated with Radmin or
Famatech. Radmin VPN is a trademark of Famatech.
