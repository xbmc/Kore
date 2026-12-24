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
