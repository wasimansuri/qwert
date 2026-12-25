# Fixed Location

Makes an Android phone (8.0 or later) report one fixed position, using Android's mock location feature. No root needed.

## Build

1. Open this folder in Android Studio and let it sync.
2. Build > Build APK(s). The file is `app/build/outputs/apk/debug/app-debug.apk`.

Or run `./gradlew assembleDebug` with the Android SDK installed.

## Set up the phone (once)

1. Install the APK.
2. Settings > About phone: tap Build number 7 times.
3. Settings > Developer options > Select mock location app > Fixed Location.

## Use

Paste coordinates such as `19.0760, 72.8777` and press Start. Press Stop, in the app or its notification, to return to the real position.

## Use with Developer options off

Run once from an adb shell, with the app already installed:

    appops set com.vasim.fixedlocation android:mock_location allow
    settings put global development_settings_enabled 0
    settings put global adb_enabled 0; settings put global adb_wifi_enabled 0

Turning Developer options off with its own switch in Settings clears the permission.
Reinstalling the app clears it too.

## Limits

Android marks these positions as mock. Apps that check for this can detect or reject them.
Some apps may still work out position from Wi-Fi, mobile network or IP address.
