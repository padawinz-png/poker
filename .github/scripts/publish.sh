#!/usr/bin/env bash
# Publishes the APK as a GitHub release, with the version.json that the in-app updater reads.
set -euo pipefail

tag="build-$BUILD"
mkdir -p out
cp app/build/outputs/apk/release/app-release.apk out/PokerTrainer.apk
notes=$(git log -1 --format=%s)

jq -n \
  --argjson versionCode "$BUILD" \
  --arg versionName "0.1.$BUILD" \
  --arg apkUrl "https://github.com/$GITHUB_REPOSITORY/releases/download/$tag/PokerTrainer.apk" \
  --arg sha256 "$(sha256sum out/PokerTrainer.apk | cut -d' ' -f1)" \
  --arg notes "$notes" \
  '$ARGS.named' > out/version.json

gh release create "$tag" out/PokerTrainer.apk out/version.json \
  --target "$GITHUB_SHA" --title "PokerTrainer 0.1.$BUILD" --notes "$notes" --latest
