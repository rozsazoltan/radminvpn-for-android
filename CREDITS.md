# Credits

OpenRad Mobile is derived from the OpenRad project
([gringoestrangeiro/openrad](https://github.com/gringoestrangeiro/openrad)).

- **estrangeiro** — original OpenRad author and Android client.
- **asimplestray** — approximately 95% of the cryptography work behind OpenRad,
  including RSA session setup, the secure handshake, and encrypted channels.
  The upstream MIT notice is preserved in [LICENSE-MIT](LICENSE-MIT).
- **@qjjer** — Simplified Chinese Android translation and investigation of the
  Android direct TCP/IPv6 interoperability problem.
- **Baptiste Rajaut (@baptisterajaut)** — robustness audit and fixes for UDP
  flow control, full-size Ethernet frames, display-name decoding, identity
  provisioning, reconnection, and TAP helper cleanup.

The protocol engine is a Kotlin port of the OpenRad engine; the wire format
follows the Radmin VPN protocol as documented by that project. This repository
is not affiliated with Radmin or Famatech.
