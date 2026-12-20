# Battery Saver

Android app (Kotlin + Compose) that limits background activity of apps you pick, using [Shizuku](https://shizuku.rikka.app/) (no root). Built for the Infinix Smart 8, Android 13. Sideload only.

## What it does

- You pick apps. For each one it sets:
  - standby bucket `restricted`
  - app-op `RUN_ANY_IN_BACKGROUND` = `ignore`
- A WorkManager job re-applies this every 15 minutes. WorkManager restores itself after reboot.
- "Restore all" puts every picked app back to normal.
- The status line shows Shizuku state and the time of the last apply.

Warning: limiting messengers, phone, SMS, keyboard or launcher delays or breaks them. "Restore all" undoes it.

## Get the APK

Open the **Actions** tab, pick the latest run, download the `battery-saver-debug` artifact, unzip, install `app-debug.apk`.

## Start Shizuku (needed after every reboot)

1. Install Shizuku from its official release page.
2. Settings > Developer options > turn on Wireless debugging.
3. Open Shizuku, pair, and tap Start.
4. Open Battery Saver and grant the Shizuku permission.

## Keep the job alive on XOS

XOS may kill background work. If "Last apply" stops moving, set this app to "No restrictions" in the system battery settings (menu name varies on XOS).

## Test

- Unit test: `gradle testDebugUnitTest`. CI runs it on every push.
- On the phone, check a picked app (replace `<pkg>`):
  - `adb shell cmd appops get <pkg> RUN_ANY_IN_BACKGROUND` should say `ignore`
  - `adb shell am get-standby-bucket <pkg>` should say `45` (restricted)

## Build locally

The Gradle wrapper jar is not in the repo. Open the folder in Android Studio and sync, or run `gradle wrapper` once with Gradle 8.9 installed.
