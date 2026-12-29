# PokerTrainer

An Android app that shows a preflop starting-hand chart by position, and trains you with more ranges, quizzes, math drills
and a flop trainer.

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

## Training data

- First to act: the same hands as the chart on the first tab.
- The small blind's split between raise and limp: a simplified split written for this app, in `Ranges.kt`.
- Facing a raise: [Leakproof 6max-100bb-norake 1.0.0](https://github.com/a-hanamoto/leakproof-preflop-ranges),
  [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). `tools/convert_ranges.py` keeps the answers to a raise and
  counts all-ins as raises. HJ is called MP.
- All-in or fold: calculated by `tools/push_fold.cpp`, which says how to run it.
- Flop: rules of thumb, in `Drills.kt`.

## Signing key

`app/signing/testing.keystore` is public so that every build can update the last one. Anyone can sign an APK with it,
so only install builds from this repository, and use a private key before publishing the app to a store.
