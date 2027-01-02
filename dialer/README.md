# GoreeCloud Dialer — Android development preview

Internal document revision: rev.1. Last edited: 2027-01-02T01:38:09+00:00.

This page explains how the app is built and tested, and how older versions worked. What the newest version, 0.6.1-dev, can do is in [Implemented features](../docs/IMPLEMENTED%20FEATURES.md).

An independently buildable **native Kotlin Android** phone app in the dedicated `GoreeCloud/dialer` repository. This is a functional source implementation proposal, **not a certified default-phone replacement**, signed release, or validated physical-device deployment.

## Scope implemented in source

- Android `ACTION_DIAL` handler, keypad with long-press +, backspace/long-press clear, strict number validation, Telecom calling, and request to become default Phone app through `ROLE_DIALER`.
- `InCallService` integration, Android 12+ native `CallStyle` notifications (legacy notifications on Android 8–11), call-specific notification action tokens, Android Telecom foreground requests, answer/reject/end, mute, supported audio-output routes, hold/resume, and DTMF.
- Optional, on-device contacts and T9/number search, contact-provider creation hand-off, contact calling/SMS, and local recent-call number search with All/Missed/Incoming/Outgoing/Declined filters (last 150 accessible records).
- Contacts and Call Log provider queries use a serial background executor, cancellation signals, loading/error states, permission rechecks and request-generation guards to prevent stale Activity callbacks. No raw provider results are written to persistent app storage.
- Telecom/CallLog presentation flags are respected for private/withheld caller IDs. Call notifications name a saved contact only as described under 0.3.8-dev, and never contain a number.
- Light/dark app-local GoreeCloud UI semantic mappings, touch-friendly controls, labels, and in-call state handling.
- GoreeShield: no trackers, Internet only for the family book a person connects, no recording, no background contact uploads, opt-in runtime access to contacts/call history, cloud/transfer backup exclusion.
- Wardveil: signature/system-bound `BIND_INCALL_SERVICE`, non-exported notification receiver, input normalization, and no direct user-data network egress.

## Build

Requires JDK 21, installed Android SDK 37.1, and Gradle 9.4.1:

```bash
cd dialer
gradle :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

The debug APK is `dialer/app/build/outputs/apk/debug/app-debug.apk`. It is a development build, **not** a standalone APK delivered through GoreeCloud/Artifacts or a phone-tested release. The repository's GitHub Actions workflow validates source policy, JVM tests, assembly, lint and packaged APK privacy policy. Separate disposable Android 26, 35 and 36 emulator jobs exercise installed UI navigation, dial intents and requested permissions; these are not carrier-call acceptance. CI archives are not standalone signed-delivery confirmation.



### Incremental development features

- **Favorites**: Mark or unmark contacts from the Contacts screen. Only numeric
  Android contact IDs are retained in app-private `SharedPreferences`; no copied
  phone numbers or names are stored for Favorites. You can clear the selection
  in Settings, and revoking Contacts permission prevents reading contact details.
- **Audio routes**: Android 14+ uses platform-provided `CallEndpoint` choices
  and `requestCallEndpointChange()` with a failure callback. Android 8–13 uses
  supported legacy audio-routing APIs. Bluetooth/earpiece switching remains
  unverified on physical phones.
- **Multiple calls**: when Android Telecom reports support, the in-call UI offers
  Add call, merge conference and swap conference. This does not force unsupported
  carrier features, and those actions still require real dual-call tests.
- **In-call keypad**: rapid DTMF key taps no longer schedule overlapping tone
  stop callbacks; dismissal always stops any in-progress tone.
- **Activity state**: In-progress dial strings and search/tab selections survive
  Android activity recreation using Android-managed instance state, not app-local
  persistent preferences or network access. Dial strings are cleared after the
  app successfully requests a new outgoing call.
- **Contact and permission handoffs**: View a contact's details using Android's
  contacts provider; open Android's app-permissions page from Dialer Settings.
  Neither action grants new privileges to GoreeCloud Dialer.
- **Local data reset**: Settings includes an explicit, confirmed clear action
  for saved Favorites IDs, dial-pad drafts, search filters and in-process
  Contacts/Call Log caches. It does not modify Android contacts, carrier call
  records, SIM configuration, or operating-system permissions.
- **Screenshot evidence**: Android emulator smoke tests may produce local-only
  blank-state screenshots for UI review. These are CI evidence, not user photos,
  phone data, product release files, or proof of visual acceptance.

## Device use and safety

Install on a **non-primary test phone** with a working carrier account. Launch; choose **Make default phone app** in Settings, then grant necessary permissions. The platform controls carrier, SIM selection and emergency routing. If the default Phone role has not been granted, the app prompts you to select it and **does not place a call**. When this app is the default, an explicit tap on **Call** uses `TelecomManager.placeCall()` for ordinary and emergency numbers. Android is responsible for emergency routing to the preinstalled system dialer, as documented by [Android's default-dialer guidance](https://developer.android.com/develop/connectivity/telecom/dialer-app).

Do **not** use this preview as your sole trusted emergency dialer. Test with provider-approved non-emergency numbers and revert in Android Settings → Default apps → Phone app. Do not place test calls to emergency services.

## Planned, not implemented

The broader product proposal includes automated on-device spam defenses, AI screening, text-based calling, translation, automatic transcripts and summaries, recording, intelligent voicemail, business menu assistance, video integrations, personal calling cards, and cross-device features. None of those advanced capabilities is claimed to work in this preview; the exact-number silencing feature is described below. Android role restrictions, carrier capabilities, lawful consent and device/OEM testing remain prerequisites.

## Verification gates before release

1. CI unit tests, lint, APK metadata and manifest/permissions inspection.
2. Disposable Android 26/35/36 emulator smoke tests: keypad/navigation, populated `tel:` intent, permission gating and packaged permission checks. Android 35 and 36 also run a simulated call: it rings, is answered, opens its keypad and ends. No carrier is involved.
3. Representative physical devices: dual SIM, carrier calls, DTMF, Bluetooth, locked-screen notifications and OEM battery management.
4. Privacy, accessibility, emergency-call preservation and platform policy review; inspect UI screenshots against GoreeCloud UI.
5. Record verified signing/provenance/checksum; deliver standalone signed APK in authorized `GoreeCloud/Artifacts/` if an APK delivery is requested.

### Architecture

`DialerActivity` displays navigation and operating-system data. `PhoneInCallService` is bound by Android Telecom. `CallSession` manages only in-process live calls and publishes UI updates. `CallActionReceiver` handles explicit app-internal notification actions only for their originating live call, rejecting stale actions. `PhoneMatcher` provides offline number/T9 matching. No server, identity account, Mesh synchronization, or Wardveil cloud feed is active.

## First verified-scope Compose migration slice — work in progress

The **Settings → Privacy and safety panel** was the first Compose migration slice inside the existing Android View screen. The app uses the shared [GoreeCloud UI 1.3.0](https://github.com/GoreeCloud/gc-ui/releases/tag/v1.3.0) Android library, pinned by checksum, using system light/dark appearance, the Lagoon palette, rounded surfaces and reduced-motion fallback. **Since 0.4.0-dev** Keypad, Recents, People, Settings and their pages are Compose (`MainScreens.kt`, with their data in `MainModels.kt`), and the old privacy panel and keypad tiles are gone. Since 0.5.0-dev the call screen and one person's page are Compose too. Only Android's own dialogs and the page on which Android asks for a SIM remain.

The activity now uses AndroidX `ComponentActivity` for the supported ComposeView lifecycle; Phone-role requests, contacts/call-log permissions, calling/DTMF, provider reads, save-state, local favorites, emergency-routing delegation and notification paths are **unchanged**. This is a preview, not a certified Phone replacement. AGP 9.2.0, Gradle 9.4.1, Android SDK 37.1 and Kotlin Compose plugin 2.2.10 are used to compile the canonical source; `minSdk=26` and `targetSdk=35` stay unchanged. CI must pass Kotlin, lint, APK permission and API 26/35/36 disposable emulator tests. Physical carrier and emergency-safety acceptance remain unverified.

## Standalone 0.2.2-dev — Compose keypad and local screening

(History. 0.4.0-dev replaced this keypad.) The keypad tile grid uses the pinned GoreeCloud UI Compose module and Lagoon accent.
The native number editor, delete/long-press clear, T9 results, call bar and
existing Telecom dispatch are retained. Compose semantics expose digit and letter
labels and long-press zero; instrumentation exercises digit insertion and deletion.

Settings → Call screening on Android 10+ has a separate OS screening-role
request, explicit enablement, add/remove/clear controls and up to 100 exact
numbers. Numbers are kept in app-private preferences, excluded from backup;
no contacts, logs, or remote lookup are added. Formatting is normalized,
but country-code variants and suffixes are never guessed. Incoming displayed
telephone numbers are eligible only if exactly selected; unknown, outgoing,
non-telephone and emergency-flagged calls are allowed. The service fails open
on local decision errors and asks Android only to silence ringing, never
to reject calls, remove history, or suppress notifications. Clearing Dialer
local data clears the screening list and disables the feature. Android may
not deliver every incoming call to screening depending on platform policy.
Do not rely on the preview for emergency calls; physical role, ring, notification,
emergency-callback, carrier and OEM acceptance remain required.

Platform reference: https://developer.android.com/reference/android/telecom/CallScreeningService

## Standalone 0.2.3-dev — speed dial, caller identity and visual consistency

Speed dial slots 2–9 store user-selected full telephone numbers in app-private
preferences. Manage them from the keypad or Settings, and long-press an assigned
key to load its number. A nonempty different draft requires confirmation before
replacement. No shortcut dispatches a call; the existing explicit Call button and
Telecom permission/role checks still apply. Remove individual slots or clear all
Dialer local data. No contact names are persisted.

Recent calls resolve names from the permission-gated in-memory Android contact
snapshot. Exact full-number formatting-only matches are accepted, ambiguous
names and country-code guesses are not. Caller display-name presentation is
respected separately from number presentation. Withheld numbers are not resolved.
The name index is computed by the existing provider worker and discarded with
the provider snapshot. Recent search supports known names and visible numbers.
The new Compose overview counts only the latest up to 150 accessible call-log
records, not lifetime totals; no extra permissions or data persistence.

The View theme uses the exact Lagoon roles of the GoreeCloud UI 1.3.0 library,
including positive/negative foreground colors. The app icon is
described under "Approved launcher provenance" below.

Physical carrier, lock-screen, SIM, accessibility, launcher and emergency
routing/callback acceptance remain pending.

## Standalone 0.2.4-dev

Explicit SIM selection and carrier voicemail access use Android Telecom's
enabled cellular phone accounts. READ_PHONE_STATE is requested only for
these optional features; the ordinary Call action does not require it.
No SIM identifiers or voicemail numbers are persisted by Dialer. A chosen
account is checked again before dispatch; emergency, short code, MMI and
unclassified targets retain Android routing. Android-requested account
selection uses Telecom's offered handles without persisting a default.
Voicemail loads a carrier-provided number after confirmation; it does not
automatically dial and is not carrier visual voicemail.

Screening adds exact-number allowlist and separate experimental hard-block
list, both bounded to 100 entries. The master screening role/toggle and
separate hard-block opt-in are required; disabling screening disables hard
blocking. Allowlisted numbers override all other rules. Withheld,
non-telephone, outgoing and emergency-flagged calls are allowed; failure
of the extra Android emergency check fails open for hard rejection.
No history or notification suppression is requested. Android decides
whether a call is eligible and may still route voicemail; physical carrier,
emergency-callback and OEM validation remain mandatory. Keep hard blocking
off on a primary phone until tested.

The shared GoreeFloatingNavigationBar is used at normal font scales; the
existing native dock is retained at 1.3x and above pending large-text
acceptance. Existing keypad and call controls remain functional paths.

CI recovery for exact emulator-owned System UI ANR uses Wait, not Close,
and still requires fresh accessibility evidence. No physical-device
automation or broad dialog dismissal is allowed.

Platform references:
- https://developer.android.com/reference/android/telecom/TelecomManager
- https://developer.android.com/reference/android/telephony/TelephonyManager
- https://developer.android.com/reference/android/telecom/CallScreeningService.CallResponse.Builder

## Standalone 0.2.5-dev — screenshot-led interface refresh

The founder's device screenshots exposed excessive repeated headers, inflated
cards, crowded full-width secondary buttons, underlined input fields and a
long settings page. The refreshed native UI uses the existing Lagoon role
tokens, a smaller page-specific header, flat ripple controls, filled inputs,
compact contact and recent-call rows, row-specific call and overflow actions,
an optional statistics panel, a compact filter selector, and four settings
sections. The Compose keypad and existing shared navigation remain; the SIM
selector now sits beside Call. Privacy/role and Telecom actions retain their
existing handlers. Android-owned role consent dialogs are not restyled.

No personal screenshot content is added to the repository. No generated
images, new permissions, remote lookups or server deployment are involved.
Visual and interaction acceptance on a physical phone remains required.

Consecutive visible exact-number calls of the same type and local calendar day are grouped; the overflow menu exposes the individual records. Withheld callers are never grouped. Settings subpages support Android Back.

## Standalone 0.2.6-dev — Radicale read-only directory

Contacts → Radicale contacts or Settings → Radicale contacts opens a separate explicit login to the existing HTTPS Radicale service. No automatic login or read at launch. Refresh is manual. The app uses the same reviewed host, user root and safe path conventions as GoreeCloud Contacts (MIT source e12901b). Only PROPFIND and REPORT are issued. TLS uses normal Android trust; redirects and cleartext are disabled. No writes, third-party photos, credential logging, automatic contact exports or background/call-triggered requests. No authentication secrets are committed.

The read is bounded to 12 address books, 1500 vCards, 32 MiB total response data and 3000 directory rows. Over-limit or failed reads do not replace the previous complete session snapshot. Names, phones, email, organization, title and favorite flag are projected from the vCard; groups, archived and trashed cards are excluded. Embedded JPEG/PNG photos follow the upstream 96 KiB limit, dimensions are validated, thumbnails are sampled and total bitmap memory is bounded. External photo references are not downloaded. Names/photos used for caller identification require exact visible telephone-number matches; ambiguous identities do not resolve. Photos are hidden in the live-call pane on a locked device. Android contacts access is optional and separate. Remote favorites are read from the server; no remote editing. Contact profiles with no supported telephone number can be viewed but not called.

This first implementation is session-only: login, directory and photos are held in memory, lost when Activity is destroyed (including rotation) or disconnected. No encrypted persistent cache or shared account credentials yet; reconnect as needed. Authenticated production read and physical device acceptance remain open. Server health/anonymous 401 verified without reading personal address books. Existing screening/Telecom policy is unchanged.

## Standalone 0.2.7-dev — optional encrypted offline directory

This supersedes the session-only restriction for explicitly opted-in users.
Session-only remains default. Remembered credentials and the last complete
bounded contact projection use authenticated AES-256-GCM encryption with
an Android Keystore key, randomized IV, and AtomicFile in noBackupFilesDir.
Restore performs no network calls; the saved timestamp identifies cached data.
A failed refresh preserves the last successful snapshot unless authentication
is denied, in which case the remembered session is cleared. Disconnect and
Clear Dialer local data erase the file and encryption key. No plaintext
fallback, contact export, write permission, or background refresh. A shared
lease prevents delayed writes from superseded Activity instances or sign-out.
Keystore access depends on the device and Android user; no device-credential
prompt is imposed so saved callers can be resolved after app startup. Remote
photos follow the locked-phone setting in the call UI. A lost/unavailable key requires
erasing the saved session and connecting again. Android test code covers
round-trip, ciphertext confidentiality checks, tamper detection, lease
invalidation and erasure using synthetic records only.

## Standalone 0.2.8-dev — expanded contact browser

CardDAV discovery captures address-book names and identifiers. The Contacts
screen filters the loaded directory by source/book; caller matching continues
to use all loaded sources. This is a display filter, not selective network
sync. Multi-number remote profiles are grouped into one row, with explicit
number selection for calls and messages. Identical remote projections in the
same book are collapsed without modifying any vCard; differing profiles and
photos remain separate. No fuzzy or cross-source merge. Profiles display
embedded photos, nicknames, addresses, birthdays and website text as well as
existing fields. No external URL is followed. Existing encrypted snapshots
can be read with missing new fields defaulting to empty; refresh for metadata.
No new permission or server. Synthetic browser and vault test data only.

## Standalone 0.2.9-dev
Explicitly opted-in foreground Radicale refresh requires a remembered session,
a focused Contacts screen, unlocked device, no call, no focused editor and
no pending operation. A monotonic schedule uses a 15-minute success interval
and five-minute failure retry; restore bounds wall-clock age. In-flight
reads can finish after navigation or pause; no new background reads start.
Manual refresh remains available. Disconnect clears the toggle and vault.
No new permission, server, remote writes or background sync service.

## Standalone 0.3.0-dev
Dedicated read-only remote profile navigation, alphabetical contact sections,
50-row pagination, keypad favorites shortcut and compact controls reuse the
pinned Lagoon theme. Android contacts retain system details. Rotation returns
to Contacts rather than serializing remote profiles. No new permissions or
network paths. Dedicated profile runtime acceptance remains pending.

## Standalone 0.3.1-dev
Selective CardDAV reads retain discovery metadata and use a nullable set of
validated book paths (all, selected, or none). Remembered scope and discovery
metadata are encrypted with the existing snapshot. Older snapshots restore
with all books selected; refresh to discover book metadata. Initial login
still fetches all books. Scope changes replace local data only on success,
including encrypted save for remembered sessions; authentication failure
clears the session. No server mutations or new permission. Call hero, timer,
and answer/decline/end actions retain Telecom presentation and capabilities.
Synthetic policy tests cover scope validation and timer bounds; live runtime
and carrier acceptance remain necessary.

## Standalone 0.3.2-dev
Conservative one-to-one cross-source display reconciliation uses exact names and
loaded supported phone-number sets. Ambiguous, mismatched, incomplete and
potentially truncated Android reads remain separate. Only All sources
consolidates rows. Underlying contacts and source-specific views remain intact.
The native Contacts launcher handoff sends no data or extras. No added permission,
server or shared credential store. Shared Identity and profile routing remain
unimplemented pending verified interoperability contracts.

## Standalone 0.3.3-dev
Screenshot-led corrections: keypad and call action in one scroll flow,
centered call label, actual gutters, grouped calling rows, compact settings
back navigation, dedicated Radicale settings with origin-aware Back, and
screening separation. Android default-role guidance uses only official
settings intents. No new permissions or server. Runtime smoke coverage now
checks call-button scroll placement and alignment and the Calling row.
Visual and carrier acceptance remain pending.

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
