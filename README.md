# PokerTrainer

An Android app that shows a preflop starting-hand chart by position.

## Install

Open [the latest APK](https://github.com/padawinz-png/poker/releases/latest/download/PokerTrainer.apk) on your phone.
After that, update from the app: tap the bug icon, then **Update now**.

## Floating chart

Tap **Overlay** to put a small + button over your other apps. Tap + to open the chart and − to close it, and drag either
one to move it. Size and opacity are in the debug menu.

## Releases

Every push to `main` runs the tests and publishes a new release. The app reads `version.json` from the latest one.

## Build

`./gradlew testDebugUnitTest assembleRelease` needs JDK 21 and the Android SDK.

## Signing key

`app/signing/testing.keystore` is public so that every build can update the last one. Anyone can sign an APK with it,
so only install builds from this repository, and use a private key before publishing the app to a store.
