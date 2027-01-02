# Roadmap

Internal document revision: rev.3. Last edited: 2027-01-02T07:47:08+00:00.

The order of work. There is no release date.

1. **Approved screens: done for now.** Setup, tips, widgets, settings, help and the call screens are on `main` since January 1, 2027, [PR #34](https://github.com/GoreeCloud/dialer/pull/34) and [PR #36](https://github.com/GoreeCloud/dialer/pull/36). The new look for the whole app followed on January 2, 2027, [PR #37](https://github.com/GoreeCloud/dialer/pull/37). Report a bug and the page AI wait for other products.
2. **Real devices: next.** Widgets on a home screen, a screen reader, and calls on a phone with service. Then a second SIM, Bluetooth, a locked phone and the saved family book. The list is in [Quality and device acceptance](../dialer/docs/QUALITY-GATES.md).
3. **Working with Contacts, Tasks and Calendar.** Each connection asks first, can be withdrawn, and is never needed for a call.
4. **Before a release.** Speed and battery use measured, a check for vulnerabilities on the exact version, recovery tested, the license notices of all libraries inside the app, real screenshots and a video in this repository, and a signed build.

## What blocks a release

- Steps 2 and 4 are not done.
- Emergency routing has only been reviewed on paper. It is never tested by calling emergency services.
