# Implemented features

Internal document revision: rev.4. Last edited: 2027-01-02T13:35:45+00:00.

State of 0.7.1-dev. This is a development preview, not a certified primary or emergency phone. Everything here is on `main`.

## Calling

- Android's phone app role, calls through Android Telecom, and a dial link from other apps.
- Slide to answer, or two large buttons. Decline, decline and write a message, silence, mute, hold, keypad tones, a choice of where to hear the call, and a second call with merge and swap where the carrier supports it.
- SIM choice and carrier voicemail access. This is not visual voicemail.
- One notification from the first ring to the end, with Mute, Speaker and End. Missed calls with Call back, Message and one reminder.
- A page for all of this, with a test call that calls nobody.
- Android routes emergency calls. Dialer does not change that.

## Finding people

- Keypad that takes a name or a number, and marks what matches. Call names the person when only one fits.
- Calls with filters, the time each call took, and who was missed on top.
- People with favorites, a letter index, and one page for each person.
- Speed dial on 2 to 9. Holding a key brings up the number and never calls by itself.
- An optional family book over CardDAV, read only, with an encrypted copy for offline use.

## Unwanted calls

- Up to 100 quiet numbers, and up to 100 that always ring.
- Refusing calls completely is experimental and off by default.

## Look and help

- Light, dark or like the phone. A choice about screenshots.
- A four-step setup guide, two tips, and seven questions with answers.
- Two widgets, Call someone and Missed calls. Names can be kept out of them.
- An animation while a call connects, and one while there are no calls yet. They stand still when Android's animations are off.

## Platforms and evidence

| Target | State |
| --- | --- |
| Android 8, 15 and 16 | Every change passes the build, the unit tests and the emulator tests, with invented people. A simulated call runs on Android 15 and 16 |
| Android 17, one real phone | 0.6.1-dev installed over the older version, opened without a crash, and kept its permissions and role. 0.7.0-dev did the same on January 2, 2027, and its test call was seen there. The phone has no service, so no call was made |
| Android 9 to 14 | Supported by the build, not tested |
| Tablets, foldables | Not tested |

## Known limits

- No real call, carrier, second SIM, Bluetooth device or emergency route has been tested.
- No person has used it with a screen reader yet.
- The widgets have not been seen on a real home screen.
- Confirmations and the sign-in window are still Android's own dialogs, and the page on which Android asks for a SIM has the old look.
- Somebody who is only in the family book shows as a number in the widget Missed calls.
- No recording, no visual voicemail, and no artificial intelligence.
