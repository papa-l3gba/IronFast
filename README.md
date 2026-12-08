# IronFast

Workout, fasting and walking tracker for Android, written in Kotlin with Jetpack Compose and Material 3.

- Workouts: push-ups, bench press, dumbbell and your own exercises; sets, reps, rest timer, lock-screen controls
- Progress: calendar, history you can edit, records, badges, weekly summary, body weight
- Fasting: timer ring with stages, goals up to 7 days, water tracker, fasting widget
- Walking: steps, distance and walks from Samsung Health (Health Connect)
- Backup file, Google Drive sync, daily reminder, home screen widgets

## Code layout (`app/src/main/java/com/ludwig/pushup`)
- `data/` saved data (same keys and file as the old HTML version), backup/sync merge, one-time move from the old app
- `logic/` stats, weeks, badges
- `workout/` workout engine and sounds
- `system/` Health Connect, Google Drive, backup file
- `ui/` Compose screens, components and pop-ups
- `AppCtl.kt` ties it together; receivers, service and widgets keep their old class names

## Build
GitHub builds it: any branch push runs **Test build (branches)** and attaches a signed APK to the run;
a push to `main` runs **Build and release IronFast** and publishes `IronFast.apk` as the latest release.
Locally: `./gradlew assembleRelease` (the signing key is read from `~/PumpItUp-keys`, never from git).
