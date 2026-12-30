# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Product

**Moment** ("One day. One moment. One memory.") is an offline daily journal for Android: Kotlin, Jetpack Compose, Material 3. Each entry has a mood, title, text, tags, photos/videos and a favorite flag. The look is sage green on warm cream (`ui/theme/`). Settings offers four colour themes (`ColorTheme`; Warm Cream is the default), each with a dark version, chosen separately from System/Light/Dark. Screens use theme colours; the other colour is for moods (`Mood.colors()` for circles, faces and chips, the same `colors().border` for the Insights charts, the stronger `Mood.chartColor` for calendar dots) and the delete button. The Figma file only defines light colours.

- Journal data stays on the phone: no accounts, server, analytics or `INTERNET` permission, and cloud backup is excluded in `res/xml/` (device-to-device transfer stays allowed). The app itself sends an entry out only when the user taps Share.
- Scope is MVP first. AdMob, Premium and export/backup are planned for later and not built. Settings shows their rows, which only say "coming soon".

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
- A new field on an entry has to be added to `Draft` (including `isEmpty`), `toDraft()`, `write()` in the repository, and `toBundle()`/`toDraft()` in `Editor.kt`.

### Editing

The route `editor/{day}?id={id}&edit={edit}&prompt={prompt}` serves both reading and writing: `EditorScreen` shows `EntryDetail` for a saved entry, and the form while editing. `prompt` starts a new entry off with the Daily Question or Gratitude text.

- The form needs a title before it can save. The mood picker and the hearts are not bound by this.
- A saved memory's date can be changed in the form. It is held beside the draft, not in `Draft`, and also moves the entry only on **Save**.
- Nothing is stored until **Save**. Unsaved text and media must survive process death, rotation and the PIN lock; the draft is kept in `SavedStateHandle`.
- The exception is the heart on the reading screen and on the Timeline, Favorites and Home's recent-memory cards, which saves at once.
- The mood picker on Home writes to one of today's entries, or creates a mood-only entry if there is none; tapping the chosen mood again clears it. "New Entry" reuses a mood-only entry instead of adding a second one.
- A mood-only entry is not a memory: lists, counts, streaks and the reminder use `isMoment` to leave it out, while the calendar and mood charts include it.

### Media import

The activity result launchers are in `MediaImporter`, owned by `MainActivity`, so a result still arrives after the app locked or was killed while the camera was open. The importer copies files into private storage and publishes their names on `app.imports`, tagged with the form's `session`. The form adds them to its draft; the database is not touched until Save. New photos are then offered for cropping and zooming (`ui/Crop.kt`): cropping writes a new file in place of the uncropped one, and the photos still waiting are kept in `SavedStateHandle`.

### Speaking instead of typing

The microphone button under the entry's text adds what is said to the end of it. `voice/Dictation` feeds the microphone to [Vosk](https://alphacephei.com/vosk/), with the model in `assets/speech/`. It all runs on the phone: do not replace it with a recogniser that sends audio away. The sound is not stored, and there is no player. The only model is English, so in other phone languages the button only says so.

### PIN lock

- `MainActivity` swaps the whole navigation graph for `LockScreen`. `SaveableStateProvider` keeps the back stack while it is gone; without it, two rotations on the lock screen lose the open form.
- Call `lock.expectExternalScreen()` before opening a picker, camera or permission dialog, or the app locks on return. Share deliberately does not call it.
- Camera and microphone are asked for through `rememberPermission` (`ui/Permission.kt`): after a refusal it shows the app's own dialog with "Open Settings". The camera app is only opened once `CAMERA` is allowed, because the manifest declares it.
- With a PIN set, `FLAG_SECURE` blocks screenshots and the recent-apps preview.

### Reminder

`ReminderWorker` is one-time WorkManager work that queues the next day's run itself, and stays quiet if today has a moment. The notification's intent must match the launcher icon's (`ACTION_MAIN`, `CATEGORY_LAUNCHER`), otherwise it stacks a second activity over an unsaved form.

## Testing on an emulator

- `uiautomator dump` fails while a text field is focused, because the blinking cursor never lets the UI go idle. A script must not fall back to an older dump.
- `adb shell monkey` turns auto-rotate back on, so set `accelerometer_rotation` after launching.
