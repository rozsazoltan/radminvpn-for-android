# Architecture

The app is one Android module with three layers.

## Engine (`app/src/main/java/com/rozsazoltan/radminvpn/engine/`)

Pure Kotlin with no Android imports, tested on the JVM. It implements the
Radmin VPN wire protocol: TLV wire format, RSA/SH handshake, encrypted channels,
membership and network operations, peer channels over direct TCP, direct UDP or
relay, RTT probes and the L3 bridge that converts IPv4 packets to and from the
Ethernet frames peers expect.

## Service (`.../vpn/`)

`RadminVpnService` is a foreground `VpnService` that owns the L3 TUN
(`26.0.0.0/8`, MTU 1500). It creates the engine through `EngineHost`, the single
process-wide owner, and calls `protect()` on engine sockets so they bypass the
tunnel. Closing the UI keeps the session; Disconnect stops it.

## Data and UI (`.../data/`, `.../ui/`)

`VpnRepository` is the contract between the UI and the engine.
`EngineRepository` implements it and maps `EngineState` into small UI models.
Settings live in plain `SharedPreferences`; the device identity and credential
live only in Keystore-backed `EncryptedSharedPreferences`. The UI has two
destinations: Connect and Settings.

## Platform limits

Android provides an IP (L3) tunnel, not Ethernet, so the app carries IPv4 only
and translates it in software. IPv6 and non-IP protocols are not supported.
Direct TCP and relay work on any connection; direct UDP is used on Wi-Fi, while
mobile data uses relay only.
