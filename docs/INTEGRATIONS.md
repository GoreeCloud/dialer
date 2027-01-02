# Integrations

Internal document revision: rev.2. Last edited: 2027-01-02T01:38:09+00:00.

What Dialer works with today, and what is only planned. No connection is needed for a normal call.

## Working

| With | What for | Limits |
| --- | --- | --- |
| Android Telecom | Calls, sound, SIMs, emergency routing | Android and the carrier decide. Dialer changes no routing |
| Contacts and call history on the phone | Names, photos, recent calls | Only after a yes. Read only |
| A family book over CardDAV | Shared family contacts | Your own server, HTTPS only, read only. Nothing is read during a call. The copy on the phone is encrypted |
| [GoreeCloud UI 1.3.0](https://github.com/GoreeCloud/gc-ui/releases/tag/v1.3.0) | Look, colors, the choice about screenshots | MIT, pinned by checksum |
| [brand-assets](https://github.com/GoreeCloud/brand-assets) | App icon | Pinned, and compared in every test run |
| GoreeCloud Contacts app | Opens it | Sends nothing |

The CardDAV reader was adapted from [GoreeCloud Contacts](https://github.com/GoreeCloud/contacts) at `e12901b3265ef8828a6b3448e2110de7d178ec5c`, MIT. The library OkHttp makes its connections, Apache-2.0.

## GoreeCloud's shared services

| Service | State |
| --- | --- |
| GoreeCloud UI | In use. The pages AI and Labs are missing |
| GoreeShield, privacy | Rules followed in the app: no tracking, no ads, no backup of private data. No connection to the service |
| Wardveil, security | Rules followed in the app, and [security reports](../SECURITY.md) go to GoreeCloud Support. No connection to the service |
| GoreeCloud Identity, GoreeCloud Mesh, Open Sync | Not connected. Dialer needs no account |

## Planned

A caller's name from Contacts, a task from a missed call, and free time from Calendar. None of these exists yet. Each needs a shared contract, permission that can be withdrawn, and tests with invented data.

An own copy of Dialer uses its builder's own server and accounts. Nothing in this repository gives access to anybody else's.
