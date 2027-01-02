# Changelogs

Internal document revision: rev.4. Last edited: 2027-01-02T13:35:45+00:00.

What changed in each development version, newest first. The [README](../README.md) describes each version in full. None of these is a release: Dialer has never been released, and every version is a development build.

| Version | Merged | What changed |
| --- | --- | --- |
| 0.7.1-dev (26) | January 2, 2027, [PR #38](https://github.com/GoreeCloud/dialer/pull/38) | The test call is announced exactly like a real call |
| 0.7.0-dev (25) | January 2, 2027, [PR #37](https://github.com/GoreeCloud/dialer/pull/37) | A new look for the whole app, sliding to answer, own notifications for running and missed calls, and the page When someone calls |
| 0.6.1-dev (24) | January 1, 2027, [PR #36](https://github.com/GoreeCloud/dialer/pull/36) | Questions and answers in Help and support |
| 0.6.0-dev (23) | January 1, 2027, [PR #34](https://github.com/GoreeCloud/dialer/pull/34) | Setup guide, two tips, two widgets, the pages Look, Screenshots and Help and support, two animations, and the remaining screens. `SECURITY.md` added |
| 0.5.0-dev (22) | December 27, 2026, [PR #33](https://github.com/GoreeCloud/dialer/pull/33) | New main screens, call screens and one page for a person |
| 0.4.1-dev (21) | December 27, 2026, [PR #32](https://github.com/GoreeCloud/dialer/pull/32) | New app icon, Front and back |
| 0.4.0-dev (20) | December 26, 2026, [PR #31](https://github.com/GoreeCloud/dialer/pull/31) | New Keypad, Recents, People and Settings |
| 0.3.8-dev (19) | December 25, 2026, [PR #28](https://github.com/GoreeCloud/dialer/pull/28) | Caller photos in full screen |
| 0.2.2-dev to 0.3.7-dev | December 2026 | Screening, speed dial, SIM choice, voicemail access, the read-only family book and its encrypted copy, and safer call controls. See the README |

## Security and privacy

- **0.7.0-dev:** two new permissions keep the notification of a running call. Only Android can report a missed call to Dialer. A typed emergency or service number is never replaced by a person.
- **0.6.0-dev:** with names hidden, the widget Call someone never calls at once. The person comes up in Dialer first. Security problems go privately to GoreeCloud Support.
- **0.3.7-dev:** with Show who it is when locked turned off, the locked screen shows no name, number or photo. A withheld caller is never shown. The saved family book belongs to one server address, and its sign-in is never sent to another.
- **0.2.7-dev:** the saved family book is encrypted with a key from Android Keystore.

## Faults fixed

- **0.7.0-dev:** a running call lost the color and the picture of its notification once it was answered, and a banner could cover the open call screen.
- **0.6.0-dev:** small drawn shapes had jagged edges on Android 8.
- **0.3.8-dev:** on Android 12 and later the app stopped when a call was answered.

## Breaking changes

A version before 0.3.7-dev cannot read a family book that 0.3.7-dev or later saved. Connect it again after going back.
