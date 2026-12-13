Integration tests that need to be executed on an Android device.

## Run tests

You can run the tests as follows:

### Android Studio

1. Select the "debug" build variant
2. Set the [Project view](https://developer.android.com/studio/projects/index.html) to Android
3. Right-click on the directory "androidTest" and select "Run tests"

### Commandline

Use a dedicated emulator for instrumentation. The test fixtures replace the debug
app's saved hosts and preferences. To run the remote and queue tests from the
top of the project with one emulator connected, use

    ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=org.xbmc.kore.tests.ui.remote

The gesture recognition tests run locally without a device.

    ./gradlew testDebugUnitTest --tests '*RemoteGestureTest'
