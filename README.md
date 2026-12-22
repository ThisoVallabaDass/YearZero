# YearZero

YearZero is an offline-first Android app that follows your day from waking up to the next wake-up. It tracks sleep, screen time, water, training, food, learning and money, and **Nila**, its built-in first mate, tells you what helped your day and what wasted it.

It has no server, no account and no ads. Everything is stored on your phone. AI is optional and off until you turn it on.

> Status: built for personal use and shared as open source. It is installed from GitHub Releases, not from the Play Store.

## What it does

The app has five tabs, each with a One Piece-style name.

### Living harbor interface

The interface uses original nautical artwork: a rocking explorer ship, a brass compass beacon,
an island chart, a lighthouse and a treasure chest. The illustrations and ocean motion are drawn
locally in Compose; no network requests are made for them. Deck → **Appearance & effects**
lets you choose the theme, turn off the new ocean animations, switch the original short sound
cues on or off, and preview the ship's bell. Interaction sounds respect silent/vibrate mode and
do not play continuously in the background.

- **Deck (home):** today's day cycle, water, unlocks and screen time, the next roadmap topic, Nila's verdict, and a light/dark theme switch.
- **Nila:** a daily verdict that compares today with your own recent days. Also a 7-day Berries (XP) chart, the Captain's Log (Markdown notes) and Den Den Mushi chats.
- **Voyage (learning):** dated learning roadmaps researched from Wikipedia, a daily topic reminder, lessons, quizzes and written recall, Vivre Cards (flashcards on a 1/3/7/14/30-day schedule), streaks, weak concepts, and search over your notes and saved pages.
- **Discipline:**
  - Sleep, inferred from overnight inactivity, plus a morning check-in.
  - An unlock counter and per-app daily limits, with bedtime blocking.
  - A 2-litre water goal with reminders and a full-screen takeover.
  - The Impulse Guardian: when a trigger word appears, it shows a popup suggesting a healthier option, then sends you to a YouTube video you chose.
  - Gym, food and body logs: workout splits with "last time" and personal records, one-tap meal quality, weight and steps.
- **Vault (money):** accounts and a ledger stored in whole paise, so there are no rounding errors. It can capture payments from UPI and bank notifications and bank SMS, with a review inbox, and has budgets, savings goals, recurring bills, net worth, CSV export and a PIN or fingerprint lock. Backups are passphrase-encrypted `.mosb` files, compatible with Money OS backups.

Health and Nila see only how many meals you bought out (Vault expenses in the Food category). They never see amounts or shop names.

## Privacy

- **The Vault never touches the network.** A unit test (`FinanceNetworkIsolationTest`) fails the build if any finance code refers to networking.
- **AI is off by default.** In Nila → AI providers you choose one of three modes:
  - **Offline:** no AI requests.
  - **Private AI:** only [Ollama](https://ollama.com) on your own computer, at a private IP address.
  - **Connected AI:** your own free-tier key for Gemini, OpenRouter, Groq or Sarvam, after a consent screen.
- **Cloud AI gets only what you type.** In Nila chats, a cloud provider gets only the message you just typed, never your notes, daily records or chat history. Lessons, quizzes and meal estimates send their own text.
- **API keys and the Vault PIN are encrypted** with a key held in the Android Keystore.
- **Impulse Guardian:** matching happens in memory. It skips password fields and never saves what you type; it keeps only timestamps and counts.
- **Learning research** uses the public Wikipedia API.

## Install

1. Download the latest `YearZero-*.apk` from the [Releases](../../releases) page and open it. Allow your browser or file manager to install unknown apps when Android asks.
2. Open YearZero → Discipline → **Ship Readiness** and grant each item. Every item says what it is for:
   - Notifications, Usage access, Display over other apps, Full-screen alerts (Android 14+), Exact alarms, Ignore battery optimisation.
   - **YearZero Guardian** (Accessibility), for app blocking and the Impulse Guardian.
   - Optional, in Vault → Payment capture: Notification access and SMS, for payment detection.
3. **Android 13 and newer block Accessibility and Notification access for apps installed from a file.** If a switch is greyed out or Android says the setting is restricted:
   1. Open **Settings → Apps → YearZero**.
   2. Tap the **⋮** menu (top right) and choose **Allow restricted settings**. Confirm with your PIN.
   3. Go back and turn the setting on.
4. On ColorOS, MIUI, One UI and other phones that close background apps aggressively, also lock YearZero in recent apps. Allow it to auto-start if your phone has that setting.

### Google Pay and the Guardian

Google Pay refuses to make payments while an accessibility service from a downloaded app is turned on. YearZero handles this: when Google Pay opens, the Guardian turns itself off and a notification reminds you to turn it back on after paying.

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
core/      database, network (AI router, HTTP), security (Keystore vault), theme and motion, guardian services
feature/   daycycle, screenguard, hydration, impulse, health, learning, nila, finance
ui/        the Compose screens for each tab
```

## Credits

- The learning engine and multi-provider AI design are adapted from **Intellora** (MIT License, © 2026 Kanishka Srinivasan and Thiso Vallaba Dass).
- The Vault is a rewrite of **Money OS**.
- The theme is a fan tribute to *One Piece*. YearZero is not affiliated with or endorsed by Eiichiro Oda, Shueisha, Toei Animation or any rights holder. All names are used only as playful labels.

## License

[MIT](LICENSE). Parts adapted from Intellora keep that project's MIT copyright notice.
