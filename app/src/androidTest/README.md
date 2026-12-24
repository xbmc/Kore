Integration tests that need to be executed on an Android device.

## Run tests

You can run the tests as follows:

### Android Studio

1. Select the "debug" build variant
2. Set the [Project view](https://developer.android.com/studio/projects/index.html) to Android
3. Right-click on the directory "androidTest" and select "Run tests"

### Commandline

Use a dedicated emulator for instrumentation. The test fixtures replace the debug
app's saved hosts and preferences. To run the whole suite from the top of the
project with one emulator connected, use

    ./gradlew connectedDebugAndroidTest

Tests run through the AndroidX Test Orchestrator, each in its own process, so a
crash fails only that test. Results are in
`app/build/outputs/androidTest-results/connected/debug/` and
`app/build/reports/androidTests/connected/debug/index.html`. Gradle uninstalls
both APKs afterwards; add
`-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true` to keep them.

To run a single package or class, add for instance
`-Pandroid.testInstrumentationRunnerArguments.package=org.xbmc.kore.tests.ui.remote`
or `-Pandroid.testInstrumentationRunnerArguments.class=org.xbmc.kore.tests.ui.music.MusicActivityTests`.

Subclasses of `AbstractTestClass` must create their `ActivityTestRule` with
`launchActivity` set to `false`: `AbstractTestClass.setUp()` adds the test host,
fills the database and only then launches the activity.

### Screenshots

`org.xbmc.kore.tests.screenshots.ScreenshotTest` opens every main screen,
populated by the mock server and database fixtures, and saves a PNG per screen
for the dark (`dark`) and light (`light`) theme variants. It is excluded from
the normal run and only runs when the `screenshotTests` property is set:

    ./gradlew connectedDebugAndroidTest -PscreenshotTests -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
    adb pull /sdcard/Android/data/org.xbmc.kore.debug/files/screenshots/dark  <destination>/
    adb pull /sdcard/Android/data/org.xbmc.kore.debug/files/screenshots/light <destination>/

The `leaveApksInstalledAfterRun` property is required, as uninstalling the app
deletes the images. Without Gradle, with both APKs installed
(`./gradlew installDebug installDebugAndroidTest`), run each variant in its own
process, then pull as above:

    for v in dark light; do
      adb shell am instrument -w -e screenshots true -e class org.xbmc.kore.tests.screenshots.ScreenshotTest#$v \
          org.xbmc.kore.debug.test/androidx.test.runner.AndroidJUnitRunner
    done

PVR and Favourites show their empty state, as the mock server has no handlers
for them. Each variant must run in its own process (the orchestrator does this
for Gradle runs). The test is skipped unless the runner argument
`screenshots=true` is given, which `-PscreenshotTests` sets, so a whole-suite
`am instrument` run reports it as skipped; add
`-e notPackage org.xbmc.kore.tests.screenshots` to leave it out entirely.

The gesture recognition tests run locally without a device.

    ./gradlew testDebugUnitTest --tests '*RemoteGestureTest'
