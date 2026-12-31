# Calendar Call Me Reminder

Personal offline Android reminder app (Kotlin + Jetpack Compose) for **OPPO CPH2251 (Android 13)**.
No login, no server, and **no `INTERNET` permission**.

## Blueprint

- Original blueprint saved at [`docs/CallMe_Reminder_Blueprint.pdf`](docs/CallMe_Reminder_Blueprint.pdf)

## Agreed Changes & Additions to the Blueprint

1. **App name on phone:** `Calendar Call Me Reminder` (used instead of "CallMe Reminder" in the blueprint).
2. **Snooze on voice screen:** After pressing **Attend**, the voice screen includes **Snooze 5 / 10 / 15 minutes**.
3. **Editable college dates:** Preloaded 2026–27 college calendar dates can be **edited and deleted**.
4. **Offline voice commands after Attend:** After the reminder is read aloud, a bundled small **Vosk** English model (`vosk-model-small-en-us-0.15`, zero LLM, zero `INTERNET` permission) listens for 15 seconds for `"snooze 5/10/15"`, `"repeat"`, or `"done"`. Microphone permission is asked only in Settings.

## Fixed App Identity (Keep Same for All Future Updates)

- **App ID (`applicationId`):** `com.calendarcallmereminder.app`
- **Current Version:** `versionCode = 5`, `versionName = "1.1.0"`
- **Signing Key:** Stored **only** in GitHub Secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`), never committed to this repo.

## Build Order Progress

- [x] **Step 1:** Call screen test (1-minute test call: locked screen, home screen, inside another app + permission settings buttons + signed APK workflow)
- [x] **Step 2:** Save reminders (Room DB), retries (5 min, max 3), missed list, reboot/update rescheduling & phone-off detection
- [x] **Step 3:** English voice (Text-to-Speech), Replay, Stop, Snooze (5 / 10 / 15 min), repeat (once / daily / weekly / custom days)
- [x] **Step 4:** Calendar month grid and 34 preloaded editable/deletable college dates (5 PM / 7 AM rules, Sunday skip, past-time skip, never recreated after update)
- [x] **Step 5:** Settings (ringtone, vibration, voice speed, default snooze, permissions), backup, restore, in-app APK update, full Material 3 Blue + White redesign
- [x] **Enhancement:** Offline Vosk English voice commands after Attend (`snooze 5/10/15`, `repeat`, `done`)