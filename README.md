# YearZero

YearZero is an offline-first Android app that follows your day from waking up to the next wake-up. It tracks sleep, screen time, water, training, food, learning and money, and **Nila**, its built-in first mate, tells you what helped your day and what wasted it.

It has no server, no account and no ads. Everything is stored on your phone. AI is optional and off until you turn it on.

> Status: built for personal use and shared as open source. It is installed from GitHub Releases, not from the Play Store.

## What it does

The app has five tabs, each with a name from life at sea.

### Captain’s Deck

The Deck opens on a ship rendered locally with OpenGL ES 3. Tap the scene to skip the first
entrance of the day. Drag to look around, pinch to zoom, and tap the crosshair to face forward.
Android Back closes the current view. The five tabs remain available throughout.

- Tap **Today** on the journal or tap the selected **Deck** tab to see wake time, sleep, water,
  unlocks, screen time, your next topic and Nila’s advice. The journal also opens your notes.
- Tap the **water cask** to log 250 or 500 ml. The bell opens sleep details and manual wake logging. The compass
  opens screen time, app limits and health. The left lantern indicates missing permissions and
  the right lantern signals when water falls behind pace.
- Turn the **wheel** or use its arrow buttons, then open the selected page: notes, study cards, gym and food, or ship readiness. The telescope opens **Search**.
- Tap **Map** on the desk to see your course.

### Map

The map lays one course out over five islands, each holding a stretch of its days. The ship lies where you really are and sails on when you finish a stretch. Tap an island for its days and tap a day to open the lesson. Drag to turn or move the map and pinch to zoom.

The gear on the name board opens **Deck settings**. Choose clock, day or night lighting, hide
object labels, turn motion off, or choose a still image or a scrolling list. The app uses the
still deck automatically when the device cannot render the scene. **Open 3D deck** returns from
the list. All ship assets are bundled with the APK, including the compressed textures, original
model and the licensed Cinzel and IM Fell fonts.

The speaker on the board toggles sound. Harbor ambience is synthesized locally after interaction
and fades out when you leave the Deck. Volume is in **Deck settings**. Sounds are off by default
and respect silent mode. No additional Android permissions are needed for the deck.

### Captain’s Cabin

On the Nila tab, tap the moon to start or resume a chat. The gear in chat opens AI settings. The journal holds your daily reviews. Tap **Library** on the bookshelf to enter the ship’s archive.

The chest holds your **berries**. Lessons, training, sleep, water, clean meals, study cards and urges you get past all pay some. Name your own treats, set a price for each, and take one when you have earned enough.

### Ship’s Library

Pick **Notes**, **Lessons** or **Research**, or tap the desk to search all three. The clock uses local time. Use **New note** for a blank page or choose a writing prompt on an empty notes shelf.

Select a result to read on parchment. The contents button jumps between sections, changes text size and switches to continuous reading. **Edit note**, **Open lesson** and **Open source** go straight to the original. Source previews contain saved excerpts. Voyage search starts at the catalogue. Motion off, picture mode and list mode also open the catalogue directly. Low-memory devices and wide displays using software rendering use this same lightweight view.

The room uses the same sound switch and volume as the rest of the ship.

### Automatic sleep estimates

On Android 9 or later with Usage access, the app checks for 20 consecutive minutes locked from 10 PM local time. It counts short unlocks and starts a fresh interval after more than two minutes of use or a visit to Instagram, YouTube or Chrome. Foreground time in recognized phone dialers is exempt. Screen lights alone do not count as unlocks.

The estimated wake time is nine hours after the current bedtime. From 4 AM, once you have rested three hours, picking up the phone counts as getting up: the day starts after 30 minutes of use, or after two minutes once seven hours have passed since the first rest period. An hour of quiet means you went back to sleep. The estimate uses the unlock time. Review the last sleep window, quiet stretches, brief checks and resets under **Discipline → Sleep & wake**. You can correct sleep times here or log waking manually with the Deck bell. Phone inactivity is only an approximation of rest.

### Other tabs

- **Voyage (learning):** dated learning roadmaps researched from Wikipedia, a daily topic reminder, lessons, quizzes and written recall, study cards (flashcards on a 1/3/7/14/30-day schedule), streaks, weak concepts, and search over your notes and saved pages.
- **Discipline:**
  - Automatic sleep and wake estimates with a seven-day history.
  - An unlock counter and per-app limits (daily time, opens per hour, bedtime) that cover the app when a limit is reached.
  - A 2-litre water goal with reminders and a full-screen takeover.
  - Urge reset: a screen you open when you feel an urge. It offers better options, including a YouTube video you chose, and counts your clean days.
  - Gym, food and body logs: workout splits with "last time" and personal records, one-tap meal quality, weight and steps.
- **Vault (money):** accounts and a ledger stored in whole paise, so there are no rounding errors. It can capture payments from UPI and bank notifications and bank SMS, with a review inbox, and has budgets, savings goals, recurring bills, net worth, CSV export and a PIN or fingerprint lock. Backups are passphrase-encrypted `.mosb` files, compatible with Money OS backups.

Health and Nila see only how many meals you bought out (Vault expenses in the Food category). They never see amounts or shop names.

## Privacy

- **The Vault never touches the network.** A unit test (`FinanceNetworkIsolationTest`) fails the build if any finance code refers to networking.
- **AI is off by default.** In Nila → AI settings you choose one of three modes:
  - **Offline:** no AI requests.
  - **Private AI:** only [Ollama](https://ollama.com) on your own computer, at a private IP address.
  - **Connected AI:** your own free-tier key for Gemini, OpenRouter, Groq or Sarvam, after a consent screen.
- **Connected AI respects the sharing setting.** Sharing your day includes conversation context and selected daily statistics. With sharing off, Nila sends only the message you type for chat. Lessons, quizzes and meal estimates use their own inputs.
- **API keys and the Vault PIN are encrypted** with a key held in the Android Keystore.
- **YearZero can't read your screen or what you type.** It has no accessibility service. App limits use Android's usage log, which holds app names and times only. Urge reset saves only when you used it and how it ended.
- **Learning research** uses the public Wikipedia API.

## Install

1. Download the latest `YearZero-*.apk` from the [Releases](../../releases) page and open it. Allow your browser or file manager to install unknown apps when Android asks.
2. Open YearZero → Discipline → **Ship Readiness** and grant each item. Every item says what it is for:
   - Notifications, Usage access, Display over other apps, Full-screen alerts (Android 14+), Exact alarms, Ignore battery optimisation.
   - App limits need Usage access. Without Display over other apps, a limit only sends a notification.
   - Optional, in Vault → Payment capture: Notification access and SMS, for payment detection.
3. **Android 13 and newer restrict some permissions for apps installed from a file**, such as Notification access and, on Android 15, Usage access and Display over other apps. If a switch is greyed out or Android says the setting is restricted:
   1. Open **Settings → Apps → YearZero**.
   2. Tap the **⋮** menu (top right) and choose **Allow restricted settings**. Confirm with your PIN.
   3. Go back and turn the setting on.
4. On ColorOS, MIUI, One UI and other phones that close background apps aggressively, also lock YearZero in recent apps. Allow it to auto-start if your phone has that setting.

### Google Pay

Google Pay refuses to pay in two cases that an app like YearZero could cause:

- **A sideloaded app has an accessibility service turned on.** The refusal stays [until the phone restarts](https://support.google.com/pay/india/answer/17165523), even after the service is off. Early builds of YearZero had such a service, the Guardian. It has been removed, and a unit test (`GooglePaySafetyTest`) fails the build if one returns.
- **[Another app is drawing over the screen.](https://support.google.com/pay/india/answer/10728104)** YearZero draws over apps only for app limits and the water takeover. It checks which app is in front first, never covers a payment app, and closes its window if one opens underneath. Without Usage access it can't check, so it never draws and sends a notification instead.

If Google Pay still shows its accessibility warning after you update from an early build, restart the phone once.

### Moving from Money OS

In Money OS, export an encrypted backup. In YearZero, open Vault → Backup and import it, then check that the totals match. Turn off payment detection in Money OS before turning it on in YearZero, or every payment will be recorded twice.

## Build from source

Requirements: JDK 17 and the Android SDK with platform 36.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
# app/build/outputs/apk/debug/app-debug.apk
```

On-device tests (Room migrations, the ledger, backup and restore):

```sh
./gradlew :app:connectedDebugAndroidTest
```

**Release builds** are shrunk with R8. To sign them, add this line to `local.properties`, which git ignores:

```properties
yearzero.signing=/absolute/path/to/keystore.properties
```

That file must contain `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Keep the keystore and its passwords out of the repository. Without them, `./gradlew :app:assembleRelease` produces an unsigned APK.

## How the code is organised

One app module, `app/`, using Kotlin, Jetpack Compose, Material 3, Room, DataStore and WorkManager. Dependencies are passed by hand through `AppContainer`; there is no DI framework.

```
core/      database, network (AI router, HTTP), security (Keystore vault), theme and motion, the always-on service, overlays
feature/   daycycle, screenguard, hydration, impulse, health, learning, nila, finance
ui/        the Compose screens for each tab
```

## Credits

- The learning engine and multi-provider AI design are adapted from **Intellora** (MIT License, © 2026 Kanishka Srinivasan and Thiso Vallaba Dass).
- The Vault is a rewrite of **Money OS**.
- The ship, its rooms, the emblem and all sounds are original work made for YearZero. The scripts that draw them are in `tools/`. The Cinzel and IM Fell fonts are used under the SIL Open Font License.

## License

[MIT](LICENSE). Parts adapted from Intellora keep that project's MIT copyright notice.
