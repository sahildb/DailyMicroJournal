# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Product

**Moment** ("One day. One moment. One memory.") is an offline daily journal for Android: Kotlin, Jetpack Compose, Material 3. Each entry has a mood, title, text, tags, photos/videos and a favorite flag. The look is sage green on warm cream (`ui/theme/`). Settings offers four colour themes (`ColorTheme`; Warm Cream is the default), each with a dark version, chosen separately from System/Light/Dark. Screens use theme colours; the other colour is for moods (`Mood.colors()` for circles, faces and chips, the same `colors().border` for the Insights charts, the stronger `Mood.chartColor` for calendar dots) and the delete button. The Figma file only defines light colours.

- Journal data stays on the phone: no accounts, server, analytics or `INTERNET` permission, and cloud backup is excluded in `res/xml/` (device-to-device transfer stays allowed). Entries leave the app only when the user asks: Share, PDF export or a backup, each to a place the user picks.
- Scope is MVP first. AdMob and Premium are planned for later and not built; the Premium card only says "coming soon". PDF export and local backup are built and free.

## Commands

```bash
# Only if Gradle cannot find a JDK from the terminal
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"

./gradlew :app:assembleDebug        # build the debug APK
./gradlew :app:testDebugUnitTest    # unit tests
./gradlew :app:lintDebug            # lint

# A single unit test
./gradlew :app:testDebugUnitTest --tests 'com.alphaved.dailymicrojournal.ExampleUnitTest.longestStreakFindsTheLongestRun'
```

`connectedDebugAndroidTest` runs on every connected device and uninstalls the app afterwards, which erases that device's journal. Set `ANDROID_SERIAL` to a disposable emulator first. The only instrumented test is the template one.

## Build setup

- Versions live in `gradle/libs.versions.toml`.
- AGP 9 has built-in Kotlin, so do not add the `org.jetbrains.kotlin.android` plugin. Room uses KSP.
- `minSdk` is 24; `java.time` works through core library desugaring.
- Only `material-icons-core` is included. Icons from the extended set will not resolve.

## Architecture

One module, one activity, no DI framework. Packages under `com.alphaved.dailymicrojournal`: `data`, `ui`, `reminder`, `voice`.

`JournalApp` owns the shared objects: `repository` (Room), `settings` (DataStore), `speech` (the speech model), `imports` (picked media on its way to a form) and `scope`. Writes run in `app.scope`, not `viewModelScope`, so leaving a screen does not cancel a save.

### Data

- Days are stored and passed around as `LocalDate.toEpochDay()`. Mood is `1` (bad) to `5` (great) or null.
- A day can hold several entries.
- Entries can be dated in the future. The calendar and Timeline show them; Home and Insights leave them out until their day.
- `Draft` is the editable form of an entry. `JournalRepository.save` replaces the whole entry from it, and a draft that is `isEmpty` deletes the entry.
- Media files live in `filesDir/photos`; the database stores file names. Imported images are always re-encoded as `.jpg`, and **any other extension is treated as a video**.
- The database is the only copy of the user's journal. A schema change needs a version bump, a `Migration` in `Database.kt` and the new JSON in `app/schemas/` committed. Never use destructive migration.
- A new field on an entry has to be added to `Draft` (including `isEmpty`), `toDraft()`, `write()` in the repository, `toBundle()`/`toDraft()` in `Editor.kt`, `encode()`/`decode()` in `data/Backup.kt` and, if it should be printed, `data/PdfExport.kt`.

### Editing

The route `editor/{day}?id={id}&edit={edit}&prompt={prompt}` serves both reading and writing: `EditorScreen` shows `EntryDetail` for a saved entry, and the form while editing. `prompt` starts a new entry off with the Daily Question or Gratitude text.

- The form needs a title before it can save. The mood picker and the hearts are not bound by this.
- A saved memory's date can be changed in the form. It is held beside the draft, not in `Draft`, and also moves the entry only on **Save**.
- Nothing is stored until **Save**. Unsaved text and media must survive process death, rotation and the PIN lock; the draft is kept in `SavedStateHandle`.
- The exception is the heart on the reading screen and on the Timeline, Favorites and Home's recent-memory cards, which saves at once.
- The mood picker on Home writes to one of today's entries, or creates a mood-only entry if there is none; tapping the chosen mood again clears it. "New Entry" reuses a mood-only entry instead of adding a second one.
- A mood-only entry is not a memory: lists, counts, streaks and the reminder use `isMoment` to leave it out, while the calendar and mood charts include it.

### Media import

The activity result launchers are in `MediaImporter`, owned by `MainActivity`, so a result still arrives after the app was killed while the camera was open. The importer copies files into private storage and publishes their names on `app.imports`, tagged with the form's `session`. The form adds them to its draft; the database is not touched until Save. New photos are then offered for cropping and zooming (`ui/Crop.kt`): cropping writes a new file in place of the uncropped one, and the photos still waiting are kept in `SavedStateHandle`.

### Export and backup

`JournalFiles` owns the file-picker launchers, on the activity for the same reason as `MediaImporter`, and publishes progress on `app.fileTask`. A file is chosen with the system's own picker, so no storage permission is needed.

- A backup is a zip: `journal.json`, then the media in `media/`. It holds no settings and no PIN, and is not encrypted.
- Restoring only adds. An entry is recognised by `createdAt`, and is replaced only if the backup's `updatedAt` is later (`planRestore`). A file from outside is untrusted: only plain media names are copied.
- A backup file outlives app versions. Keep reading old ones, and raise `Format` in `Backup.kt` only when an older app could not read the new file correctly. A new optional key must have a default in `decode()`.
- The PDF holds memories only (`isMoment`). Videos are only counted.

### Speaking instead of typing

The microphone button under the entry's text adds what is said to the end of it. `voice/Dictation` feeds the microphone to [Vosk](https://alphacephei.com/vosk/), with the model in `assets/speech/`. It all runs on the phone: do not replace it with a recogniser that sends audio away. The sound is not stored, and there is no player. The only model is English, so in other phone languages the button only says so.

### PIN lock

- `LockScreen` has its own number pad, so no keyboard app sees the PIN. `Settings.pinLength` sets the number of boxes; a PIN from before it was stored gets a ✓ key until the first unlock.
- `MainActivity` swaps the whole navigation graph for `LockScreen`. `SaveableStateProvider` keeps the back stack while it is gone; without it, two rotations on the lock screen lose the open form.
- The PIN is asked when the app is opened fresh, not on coming back to it. That is the owner's choice: do not add a lock on `onStop` without asking. Swiping the app away, or Android closing it, locks it again.
- Camera and microphone are asked for through `rememberPermission` (`ui/Permission.kt`): after a refusal it shows the app's own dialog with "Open Settings". The camera app is only opened once `CAMERA` is allowed, because the manifest declares it.
- With a PIN set, `FLAG_SECURE` blocks screenshots and the recent-apps preview.
- Fingerprint unlock is on top of the PIN, never instead of it. Ask for the prompt only while the activity is resumed; asked for otherwise, it is silently refused.

### Reminder

- An `AlarmManager` alarm, received by `ReminderReceiver`, which books the next day's. It stays quiet if today has a moment. Do not go back to WorkManager: its work waits while the phone is idle.
- Android forgets alarms on restart and force stop, so `Reminder.restore` books again on app start and from the receiver (restart, app update, clock or time zone change).
- The alarm is exact where "Alarms & reminders" is allowed (by itself up to Android 13); otherwise it can be an hour late, and Settings offers the system page. Do not switch to `USE_EXACT_ALARM`: Play limits it to alarm and calendar apps.
- The pop-up comes from the channel's high importance. An app cannot raise a channel's importance later; that takes a new channel id.
- The notification's intent must match the launcher icon's (`ACTION_MAIN`, `CATEGORY_LAUNCHER`), otherwise it stacks a second activity over an unsaved form.

### Splash screen

- `ui/Splash.kt`, over `MainActivity`'s content, on a fresh start only. It is light in every theme, as the artwork is. The animation waits until Android's start screen is off the app and for the slow first frames, and the app is composed behind it only once it has played, so the motion starts early. The lock screen is composed after the splash has gone, so its fingerprint prompt does not open over it.
- The activity starts in `Theme.DailyMicroJournal.Splash` and switches to the normal theme in `onCreate`. While the app loads, Android shows the diary in the middle (`res/drawable/splash_icon.xml`, or `splash_start.xml` before Android 12), and `SplashScreen` starts from exactly that: keep the diary's size and place the same in all three.

## Testing on an emulator

- `uiautomator dump` fails while a text field is focused, because the blinking cursor never lets the UI go idle. A script must not fall back to an older dump.
- `adb shell monkey` turns auto-rotate back on, so set `accelerometer_rotation` after launching.
- Going Home and back does not lock. To see the lock screen, force-stop the app and open it again.
- A fingerprint can be tried with `adb emu finger touch <id>`, after enrolling one in the emulator's settings.
- To check the reminder on an idle phone: screen off, `adb shell dumpsys battery unplug`, `adb shell dumpsys deviceidle force-idle`; undo with `deviceidle unforce` and `battery reset`. `adb shell dumpsys alarm` shows what is booked.
- `adb screencap` is black while a PIN is set; `adb emu screenrecord screenshot <folder>` still captures the screen.
