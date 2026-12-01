# GoreeCloud Dialer

Native, open-source Android phone application for the GoreeCloud family ecosystem, inspired by the usability of Samsung Phone and Google Phone without copying proprietary code or artwork.

**Development preview — not a certified emergency or primary phone replacement.**

- Offline keypad, T9 contacts, favorites and filtered recents.
- Android Telecom default-phone integration and live call controls.
- No Internet permission, advertising, analytics, account requirement, or server.
- Optional exact-number call silencing on Android 10+ with separate Android screening role and explicit enablement; no automatic rejection or remote lookup.
- Android 8+ (API 26); carrier and OEM feature availability varies.

[Build, implementation details, and test gates](dialer/README.md) · [MIT license](LICENSE)

## Provenance

Standalone source snapshot of the existing MIT-licensed GoreeCloud Android Defaults dialer at [414e407dc2002555e2dea840ef2af1291bf0a2cf](https://github.com/GoreeCloud/android-defaults/commit/414e407dc2002555e2dea840ef2af1291bf0a2cf). Upstream history and other applications are untouched. The shared GC UI source copy retains its own MIT notice and pinned provenance. The standalone preview selects the existing canonical Lagoon accent for the Compose keypad tiles and privacy panel; other screens and the number editor still use native Views.

## Roadmap

- Full canonical Compose migration, accessibility and responsive layouts.
- Qualify opt-in local screening on physical devices before considering hard blocking or additional caller-intelligence policies.
- SIM choice, voicemail access, richer contacts and call history.
- Optional on-device caller intelligence, subject to device capability, privacy and consent.
- Physical call lifecycle, lock-screen, Bluetooth, multi-SIM and emergency-routing review before stable release.

No server is necessary for the core app. Optional future integration requires separate privacy/security review. No real emergency calls for testing.
