# GoreeCloud Dialer

**Internal document revision:** rev.7  
**Last edited:** 2027-01-02T13:35:45+00:00

**Reach the people who matter.**

Native, open-source Android phone application for the GoreeCloud family ecosystem, inspired by the usability of Samsung Phone and Google Phone without copying proprietary code or artwork.

**Development preview — not a certified emergency or primary phone replacement.** The newest version is 0.7.1-dev. It has not been released.

- Offline keypad, T9 contacts, favorites, speed dial and filtered recents with local contact names and bounded call statistics.
- Android Telecom default-phone integration and live call controls.
- Optional read-only Radicale CardDAV over HTTPS; no advertising, analytics, required account, or new server. Cellular and Android-contact functionality works disconnected.
- Optional exact-number call silencing on Android 10+ with separate Android screening role and explicit enablement; no automatic rejection or remote lookup.
- Android 8+ (API 26); carrier and OEM feature availability varies.

[Build, implementation details, and test gates](dialer/README.md) · [MIT license](LICENSE)

[Implemented features](docs/IMPLEMENTED%20FEATURES.md) · [Planned features](docs/PLANNED%20FEATURES.md) · [Roadmap](docs/ROADMAP.md) · [Changelogs](docs/CHANGELOGS.md) · [Integrations](docs/INTEGRATIONS.md) · [Competitive objectives](docs/COMPETITIVE-OBJECTIVES.md)

## Provenance

Standalone source snapshot of the existing MIT-licensed GoreeCloud Android Defaults dialer at historical commit `414e407dc2002555e2dea840ef2af1291bf0a2cf`. That repository was deleted on December 12, 2026, so the commit can no longer be opened. The shared [GoreeCloud UI 1.3.0](https://github.com/GoreeCloud/gc-ui/releases/tag/v1.3.0) library (MIT) is pinned by checksum. Since 0.5.0-dev the screens are Compose screens in the Lagoon colors. Confirmations and the sign-in window are still Android's own dialogs, and the page on which Android asks for a SIM is still made of native Views.

## Roadmap

- Replace Android's own dialogs and the page for choosing a SIM with Dialer's own screens, and accessibility acceptance.
- Qualify opt-in local screening on physical devices before considering hard blocking or additional caller-intelligence policies.
- Optional on-device caller intelligence, subject to device capability, privacy and consent.
- Physical call lifecycle, lock-screen, Bluetooth, multi-SIM and emergency-routing review before stable release.

Security problems go privately to GoreeCloud Support, see [SECURITY.md](SECURITY.md).

No server is necessary for the core app. Optional future integration requires separate privacy/security review. No real emergency calls for testing.

### 0.2.4-dev qualification scope
- Optional Android phone-state access for enabled SIM account selection and carrier-configured voicemail number loading. Normal Call stays Android-routed; explicit account selection excludes short codes and emergency or unclassified numbers.
- Android Telecom-requested account chooser handles platform select-account state.
- Exact allowlist and separately enabled experimental hard blocking; allowlist overrides reject/silence, emergency uncertainty permits the call, Android call-log and notification suppression are not requested.
- Canonical Compose floating navigation at normal font sizes, existing large-text navigation fallback retained.
- Carrier voicemail access is **not visual voicemail**. No message download, recording, AI, VoIP, network access or new server is included.

### 0.2.5-dev interface refresh
- Compact, section-specific page headings; flat ripple controls; rounded number/search fields; refined Compose keypad and a compact separate SIM action alongside Call.
- Compact recents and contacts rows with initials or call-direction indicators, explicit call actions and secondary-action menus; no new data collection.
- Call overview on demand and a single filter selector instead of a horizontally clipped strip.
- Settings overview separates Calling, Caller ID & screening, Permissions, and Privacy & data. All existing role and consent controls remain accessible; Android-owned role dialogs are unchanged.
- This is a hybrid native View/Compose redesign; full Compose conversion and real-phone accessibility acceptance remain open.

Consecutive visible exact-number calls of the same type and local calendar day are grouped; the overflow menu exposes the individual records. Withheld callers are never grouped. Settings subpages support Android Back.

### 0.2.6-dev Radicale directory
Open Contacts → Radicale contacts (also in Settings). Enter your own HTTPS CardDAV origin, username and password directly in the app. Connect and Refresh explicitly read address books beneath the authenticated user's root at that origin. Contacts with phone numbers, multiple numbers, email, organization, title, favorites and supported embedded JPEG/PNG photos are available alongside Android contacts. Archived, trashed and group cards are excluded. Caller identification remains exact and local to loaded snapshots; no network request during calls or screening. Remote profiles are read-only and not inserted into Android Contacts. External image URIs are never fetched. The session is memory-only; Activity recreation or disconnect clears it. Android INTERNET permission is now required for this user-selected feature. No new server or contacts write permission.

Adapted read-only CardDAV and vCard/photo validation from GoreeCloud/contacts at e12901b3265ef8828a6b3448e2110de7d178ec5c under the same MIT copyright/license. No authenticated production contact data used in CI.

### 0.2.7-dev encrypted offline Radicale directory

Isolation candidate: new encrypted snapshots use an authenticated version-2 envelope containing the exact normalized server origin. Old version-1 snapshots remain readable offline without returning saved passwords to the network session. There is no automatic migration, credential reuse or origin inference. Keep the old offline directory, explicitly erase it, or choose Connect safely and enter fresh credentials. Explicit Download and replace retains the old encrypted snapshot until a complete independent read and atomic encrypted save succeed; failed authentication, read, stale lease or save retains the old offline records. A successful replacement removes the previous local snapshot and never transfers its records or credentials. Automatic refresh remains off until opted in. Downgrading cannot read version-2 snapshots. Physical-device Keystore and migration acceptance remain required before release.
The optional **Remember sign-in and contacts on this device** checkbox is off by default. On successful authenticated read, it encrypts the account credentials and bounded directory projection (including supported embedded photos) with Android Keystore AES-256-GCM in the app's no-backup directory. Restore is local only, with the saved timestamp; network reads still require Connect or Refresh. Disconnect and Clear Dialer local data delete the snapshot and key. An authentication failure clears the remembered session. No new permission, new backend, plaintext fallback, or background sync. Synthetic Android Keystore round-trip, ciphertext tamper and stale-write tests are included; physical and authenticated qualification remain required.

### 0.2.8-dev expanded Radicale browser
Browse loaded contacts by Android source or Radicale address book, search nicknames and organization/title, and see larger profile photos and additional address, birthday and website fields. Multi-number profiles use a single list row and explicit number selection for calls/messages. Identical records in the same address book are collapsed for display only; conflicts and different books remain separate. No server mutation or external website navigation. Previously saved contacts remain readable; refresh to retrieve new metadata. Empty books are not shown in the loaded-contact filter.

### 0.2.9-dev foreground automatic refresh
After a successful remembered login, opt into Contacts → Radicale contacts → Automatically refresh while viewing Contacts. Reads start only on the visible, unlocked Contacts tab with no active Telecom call, focused editor or pending operation. The interval is 15 minutes after success, five minutes after failure; the saved timestamp is shown. A read already in progress may finish after navigation or pause. No background service, new permission, server mutation or call-triggered read. Disconnect disables the preference and erases the saved session.

### 0.3.0-dev contact navigation and UI polish
Tap a Radicale contact to open a dedicated native read-only profile with avatar, explicit call/message actions and contact fields. Android contacts retain their system details route. Profiles are not serialized into Activity state. Alphabetical browsing uses Latin A–Z with accent normalization and # for other names; the loaded directory is paginated in 50-row increments. Keypad favorites shortcut, compact controls, handset icon and meaningful Recents/Contacts empty states reuse existing Lagoon design tokens. No new permissions, server or contact writes.

### 0.3.1-dev selective sync and call presentation
After the first successful refresh, Contacts → Radicale contacts → Choose address books to sync lets you select individual discovered books (including empty books), all books including future ones, or none. Only selected books receive contact REPORT requests; metadata discovery still covers the account. The selected scope is saved in the encrypted remembered directory after a successful download and save. A failed scope change retains the previous scope and snapshot, except authentication denial clears the session. Initial sign-in still reads all books. No remote writes. The refreshed in-call presentation centers caller identity, displays a bounded connected-call timer, and uses prominent answer/decline/end buttons with stale-call checks. Existing Telecom and presentation privacy controls remain in place. Real carrier and selective-sync acceptance remain pending.

### 0.3.2-dev cross-source contact reconciliation
All sources collapses unambiguous one-to-one Android/Radicale display links only when exact trimmed names and complete loaded supported normalized phone-number sets agree. Reconciliation is disabled if the Android read reaches its 1500-row bound or is incomplete. The Radicale row retains the Android favorite indication and a link to Android contact details. Individual source views remain separate. No writes, fuzzy matches, or permanent merges. Open GoreeCloud Contacts launches its verified native package without credentials, contact identifiers or extras. Shared sign-in and profile-level cross-app routing remain pending.

### 0.3.3-dev screenshot-led layout corrections
The keypad and centered Call action now share one scroll flow. Real vertical gutters, compact settings navigation, grouped Calling actions, consistent row controls and screening dividers address screenshot-reported layout problems. Connected Radicale settings have a dedicated scrollable page with status, synchronization, address-book scope and confirmed disconnect. Android Phone role failure displays guidance and an App info shortcut; no role restriction is bypassed. The implementation is still a hybrid native View/Compose UI and requires visual and physical-phone acceptance.

### 0.3.4-dev — Telecom lifecycle hardening

Call registrations are owned by the current Android InCallService instance. Late service events and previously registered callbacks cannot remove or change a replacement session; stale audio-endpoint completions and notification refreshes are ignored. No new permissions or changes to Android emergency routing. Synthetic token regression and hosted checks are required; physical carrier and service-recreation acceptance remain open.

### 0.3.5-dev — physical-device feedback

Android 12+ requires optional READ_PHONE_NUMBERS for getPhoneAccount account details; requested only through explicit SIM/voicemail or Calling permission controls. No own-number field is accessed or stored; no automatic permission grant. Distinguishes denied account access from no enabled SIMs. Empty keypad SIM action explains the required number. Default app guidance links to Android settings without bypass. Top-aligned keypad keeps fixed Call controls, and Contacts combines search/alphabet controls with a compact top action row. No change to emergency classification or Android routing. Physical qualification remains pending.

### 0.3.6-dev — safe Phone app handoff

When the Phone role is unavailable or not held, a user-confirmed ACTION_DIAL handoff can open only the current distinct Android default Phone app with the reviewed number. The user confirms the call there; SIM selection is not transferred. Service/MMI codes are not forwarded. No automatic calls, role changes, permission grants or fallback retries. Direct calls while default still use TelecomManager.placeCall, including Android-managed emergency routing. Ignore call-screen intents without a live Telecom call; only explicit IME Go submits the keypad. Permission failures return to the visible draft. Fresh CI and physical acceptance remain required.

### 0.3.7-dev — private call presentation and audio control guards

With Show who it is when locked turned off, incoming calls above the lock screen display a generic label, not a name, number, photo or initials. A withheld caller is never shown, locked or not. Audio controls revalidate the current service and foreground call, current mute state and available route before acting. No automatic route change, new permission, or change to emergency routing. Physical lock-screen, Bluetooth and carrier acceptance remain pending.

### Approved launcher provenance

The app icon is Front and back, two modern phones, which the founder chose on December 27, 2026. It replaces the Rotary dial of December 25, 2026. The files are byte-identical to [brand-assets](https://github.com/GoreeCloud/brand-assets/tree/f9758168e9dc62ddc280afead31e2e0494ef4ca9/products/dialer), pinned in `dialer/brand-pin.json` (or `brand-pin.json` in the Android project), and offline CI checks them. Android's themed icons use its one-color version. The small handset glyph on call buttons and notifications still comes from Google Material Icons, so the APK carries its Apache-2.0 license and notice in assets/licenses. No graphic license or trademark permission is given.

### Interrupted offline directory recovery

Recognizes Android AtomicFile legacy committed backups and lets Android restore them before AES-GCM authentication; ignores uncommitted replacement files. Disconnect checks that all snapshot remnants are removed. Synthetic instrumentation tests exercise restart recovery, partial replacement, and uncommitted-file rejection. No changes to network requests, credentials, or storage encryption.

### 0.3.8-dev full-screen caller photos

The call screen is new, after the drawings the founder approved on December 25, 2026. A caller's photo fills the screen while it rings and during the call. Without a photo, the person's color fills it; an unknown caller is gray. Mute, keypad, sound, hold, add call, merge, swap and end sit at the bottom.

- **Photo quality:** for a contact saved on the phone, Dialer asks Android for the large photo and decodes it at the size of the screen. Photos from the family address book are only as good as Contacts saves them, today at most 384 pixels.
- **Finding the caller:** the same number matches with and without the country code, using the phone's own country. Similar numbers never match, and two different people with one number show as the number.
- **Locked phone:** name and photo show by default, and Settings, When someone calls turns that off. A withheld caller is never shown.
- **Banner:** the call notification names a saved contact and shows the photo. It never does for a withheld or unknown caller, or against the locked-phone setting.
- **Fixed:** on Android 12 and later the app stopped when a call was answered, because Android refused the notification for an ongoing call. That call now has an ordinary notification with an End button.
- **Memory only:** what was looked up is kept for the live call and dropped when it ends. No new permission, no network request.

Checked in CI with invented people: every state of the screen, and a simulated call on Android 15 and 16. Not checked: a real phone or carrier. Icons on this screen come from Keyline (MIT, notice in assets/licenses). Call recording is not part of this version.

### 0.4.0-dev new Keypad, Recents, People and Settings

The four main screens are new, after the drawings the founder approved on December 25, 2026. Earlier sections on this page describe how older versions looked.

- **Keypad:** type a name or a number. Matches show on top with the matching part marked. Favorites, voicemail and speed dial are there while nothing is typed. Holding 2 to 9 brings up its person and never calls by itself.
- **Recents:** calls by day with All, Missed, Incoming and Outgoing. Tap a call for Message, All calls and Person.
- **People:** favorites, search, a letter index, and whose people to show.
- **Settings:** plain pages for calls, speed dial, quiet callers, contacts and what Dialer can see. "Radicale" is now called the family book.
- **Colors:** a person without a photo has the same color on every screen, worked out from the name.
- **Large text:** rows grow and times move to their own line, so names stay readable. On the keypad the size stops at 1.5 times so Call stays on the screen.
- **Unchanged:** calling, permissions, emergency routing, storage and network use. No new permission.

Checked in CI with invented people on Android 8, 15 and 16, in light, dark and large text, and with a simulated call on Android 15 and 16. Not checked: a real phone with a SIM, a screen reader used by a person, or a carrier. Icons come from Keyline (MIT, notice in assets/licenses).

### 0.4.1-dev new app icon

The app icon is now Front and back: two modern phones, one showing its cameras and one a green call button. It also shows for a withheld caller and where the app asks to read the call history. Nothing else changes: no new permission, and calling, storage and network use are as before.

### 0.5.0-dev revamped screens

The main screens and the call screens are new, after the drawings the founder approved on December 27, 2026. Sections above describe how older versions looked.

- **Three places in the bar:** Calls, Keypad and People. Settings opens from a button at the top, and Back returns to where it was opened.
- **Calls:** somebody who was missed in the last two days and not spoken to since stands on top, with Call back and Message. Hidden numbers and quiet callers are never put there. A bar shows how long each call took.
- **Keypad:** one solid panel with large keys, favorites above it, and voicemail on 1 when held. Holding 2 to 9 still brings up its person and never calls by itself.
- **People:** favorites as large pictures, then everybody by letter.
- **One page for a person,** from the phone or the family book: photo, numbers with their kind, a star, recent calls with them, and what the family book knows. The phone's own contacts used to open in another app. That is still possible under More.
- **Calls in progress:** Decline and Answer are two halves of one wide bar, and the buttons of a call form one block. Without a photo, the first letter of the name fills the screen in the person's color. An unknown caller is gray by day and by night.
- **Photos:** a sharp photo is read once, away from the screen, and kept in memory for at most three people. It is dropped when the app reads its lists again.
- **Unchanged:** calling, emergency routing, storage and network use. No new permission. From the phone's contacts, Dialer now also reads what kind of number it is, such as Home or Mobile.

### 0.6.0-dev setup guide, tips, widgets and the remaining screens

After the drawings the founder approved on December 27, 2026.

- **Setup guide:** four steps on first use. Only somebody who opens Dialer from its icon gets it. A number to dial or a call never waits for it, and somebody who already uses Dialer as the phone app does not see it. It asks for nothing that Android does not ask again.
- **Two tips** on the keypad, each pointing at the real key or field. Settings, Help and support, shows them again. The tip stands above its key, and moves to the other side only when it does not fit there. The emulator test measures the whole bubble and its pointer against the highlighted key.
- **Two widgets,** Call someone and Missed calls. A tap on a face calls, unless that person has several numbers or Dialer is not the phone app: then the number comes up on the keypad. No other app can use this way to call. While Call someone is on the home screen, up to four favorites are kept in the app's own storage, and they are erased with the last such widget. Names and faces can be kept out of widgets: Call someone then shows the same figure for everybody, with a number, and no initials, photos or name-derived colors. A tap on such a figure never calls at once: the person comes up in Dialer first. Somebody who is only in the family book shows as a number in Missed calls, because Dialer keeps that book encrypted and opens it only while it is in use.
- **Look:** like the phone, always light or always dark. **Screenshots:** allow, allow until leaving, or block. The window for signing in starts blocked and has its own choice. This uses the shared setting of GoreeCloud UI.
- **During a call:** the other call stands at the very top with Merge and Swap, the keypad of a call stands at the bottom and shows its tones large, and a phone that hides the caller shows the two phones of the icon.
- **Two animations of its own:** three dots travel between the phones while a call connects, and a phone dozes while there are no calls yet. Both stand still when Android's animations are off, and stop when they are not on screen.
- **Not in it yet:** the AI page, which waits for the next GoreeCloud UI release; reporting a bug, which waits until GoreeCloud Support takes reports, and GoreeCloud Labs.
- **Unchanged:** emergency routing and network use. No new permission.

### 0.6.1-dev questions and answers

After the drawing the founder approved on January 1, 2027. Settings, Help and support, answers seven common questions. One answer is open at a time, and most have a button to the page where it can be solved. It works offline and reads nothing. No new permission.

### 0.7.0-dev the person is the screen

After the drawings the founder approved on January 1, 2027.

- **Calls:** the photo fills the screen, and its own dark color surrounds words and buttons. Without a photo it is the person's color with a large letter. Sliding answers, so a pocket does not; two large buttons can be chosen in its place, and a screen reader gets a plain Answer button. Message declines and opens the messaging app, and never sends anything by itself. Silence stops the ringing.
- **Keypad:** no boxes around the keys, favorites as round faces. Call names a person when what was typed can only mean them. Emergency and service numbers, codes with star or pound, and complete numbers are always called as typed. Holding Call chooses a SIM.
- **Calls, People, one person, Settings:** new letters, shapes and colors. "Called you, 12 min" takes the place of symbols.
- **Notifications:** a call keeps one notification from the first ring to the end, in the color of the photo, with Mute, Speaker and End. Dialer now shows missed calls itself, with Call back and Message, and reminds once after ten minutes unless that was changed. None of them shows a number that belongs to a saved name.
- **When someone calls:** a new page in Settings for all of this, with a test call that calls nobody.
- **New permissions:** `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_PHONE_CALL`, only for the notification of a running call. Android lets only the phone app use them and asks nobody. The part that hears about missed calls accepts that message from Android alone.
- **Letters:** Figtree by The Figtree Project Authors, under the SIL Open Font License 1.1. It is inside the app, with its license, so nothing is fetched.
- **Unchanged:** emergency routing and network use.

### 0.7.1-dev the test call looks like a real one

The test call under When someone calls left out one thing that a real call has: the right to open over the lock screen. Now both are announced in the same way. Where another app has switched off Android's notification panel, no app can show a banner; Full screen works there too. No new permission.
