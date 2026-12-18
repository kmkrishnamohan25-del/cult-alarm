# Cult Alarm

A small Android app that rings a loud, real alarm 55 minutes before each Cult class on your phone's calendar. It uses no Accessibility service and no screen overlay, so it won't upset GPay.

## How it works

- Reads events from every calendar synced to the phone (Google Calendar included).
- A class matches if its **location contains "cult"**, or its **title contains** one of: cult, HRX, adidas strength, Dance Fitness. You can change both lists in the app.
- Each match gets an alarm 55 minutes before it starts (change the minutes in the app).
- The calendar is re-checked every day at 10 PM, at least every 3 hours, when you open the app, after a reboot and after a time zone change. Moved or deleted classes are taken off.
- The alarm loops your chosen alarm tone on the alarm channel at full alarm volume (switchable), vibrates, and shows a full-screen Stop / Snooze screen over the lock screen. It stops by itself after 10 minutes.
- Declined, cancelled and all-day events are skipped.
- **Seeing when it will ring:** the app's home screen shows the next alarm at the top. A quiet notification ("Alarm set for 5:35 AM") appears whenever the alarm times change, and once each night at the 10 PM check. Android also shows the alarm clock icon in the status bar.

Other constants (daily check hour, snooze length, auto-stop) are at the top of `Prefs.kt`.

## Build

1. Open this folder in Android Studio (File > Open). Let Gradle sync; Studio may offer to update the Gradle plugin, which is fine.
2. Build > Build App Bundle(s) / APK(s) > Build APK(s).
3. The APK is at `app/build/outputs/apk/debug/app-debug.apk`.

From a terminal instead: `./gradlew assembleDebug` (needs the Android SDK, with `sdk.dir` in `local.properties` or `ANDROID_HOME` set).

## Install

- Plug the phone in with USB debugging on and press Run in Studio, or
- copy `app-debug.apk` to the phone and open it. Android will ask you to allow installs from that app (Files or Chrome) once.

## First run

Open Cult Alarm and grant what the Setup list shows:

1. **Calendar** and **Notifications** (asked on first open).
2. **Exact alarms**: automatic on Android 13+. On Android 12 a button opens the setting.
3. **Full-screen alarms** (Android 14+): a button opens the setting. Without it the alarm still rings, but shows as a notification instead of taking over the lock screen.
4. **Battery optimisation off**: strongly recommended, so the phone doesn't delay the background calendar checks. On Xiaomi, Oppo, Vivo, Realme, OnePlus and Samsung phones also allow **Autostart** and set battery to **No restrictions** for Cult Alarm in the phone's own settings (see dontkillmyapp.com for your model).

Then press **Test alarm in 10 seconds**, lock the phone and check it rings. Pick a heavier tone with **Alarm sound** if you like.

## Notes

- The class has to be on a calendar that syncs to the phone. In Google Calendar's app settings, make sure that calendar is ticked and syncing.
- Alarms are scheduled up to 36 hours ahead; a class added later is picked up at the next check, or right away if you open the app.

## Getting the APK from GitHub

Every push to `main` builds the app on GitHub. The APK is attached to the **Latest build** release (Releases on the repo page), as `cult-alarm.apk`. Open that on the phone, download it and install it.
