#!/bin/bash
# ios-shots.sh <simulator udid> [names,comma,separated]   Photographs the iPhone app (ios/GuideShots.swift) in SHOT_LANG on the running server
# into out/guide-<lang>/. The app is installed fresh when no names are given. The app must be built for the Simulator (CLAUDE.md).
# SHOT_TESTS: only these test methods (test4Inventory...). TZ: the time zone of the server, given to the app too.
. "$(dirname "$0")/env.sh"
udid="$1"; only="$2"
app="$REPO_ROOT/nomd-ios/target/DerivedData/Build/Products/Debug-iphonesimulator/nomd.app"
out="$SHOT_ROOT/out/guide-$SHOT_LANG"; mkdir -p "$out"
region=$([ "$SHOT_LANG" = sk ] && echo sk_SK || echo en_GB)
if [ "$(xcrun simctl spawn "$udid" defaults read -g AppleLocale 2>/dev/null)" != "$region" ]; then
  xcrun simctl bootstatus "$udid" -b >/dev/null
  xcrun simctl spawn "$udid" defaults write -g AppleLanguages -array "$SHOT_LANG"
  xcrun simctl spawn "$udid" defaults write -g AppleLocale "$region"
  xcrun simctl shutdown "$udid"
fi
xcrun simctl bootstatus "$udid" -b >/dev/null
xcrun simctl ui "$udid" appearance light
xcrun simctl status_bar "$udid" override --time 9:41 --batteryState charged --batteryLevel 100 --cellularBars 4 --wifiBars 3
[ -z "$only$SHOT_TESTS" ] && xcrun simctl uninstall "$udid" io.github.enerccio.nomd
xcrun simctl install "$udid" "$app"
cd "$SHOT_ROOT/ios" && xcodegen -q || exit 1
# the Simulator does not know the names of time zones and falls back to GMT: the offset instead
app_tz="$SHOT_APP_TZ"; [ -z "$app_tz" ] && [ -n "$TZ" ] && app_tz="GMT$(date +%z)"
tests=(); for t in $SHOT_TESTS; do tests+=("-only-testing:GuideShots/GuideShots/$t"); done
env TEST_RUNNER_GUIDE_LANG="$SHOT_LANG" TEST_RUNNER_GUIDE_CATALOG="$REPO_ROOT/nomd-ios/App/Localizable.xcstrings" TEST_RUNNER_GUIDE_OUT="$out" \
  TEST_RUNNER_GUIDE_ONLY="$only" TEST_RUNNER_GUIDE_SERVER="127.0.0.1:$SHOT_PORT" TEST_RUNNER_GUIDE_TZ="$app_tz" \
  nice -n 10 xcodebuild -jobs 3 test -project GuideShots.xcodeproj -scheme GuideShots -destination "platform=iOS Simulator,id=$udid" \
  -derivedDataPath "$SHOT_ROOT/.run/ios" CODE_SIGN_IDENTITY=- "${tests[@]}" > "$SHOT_ROOT/.run/ios-shots.log" 2>&1
grep -E '^SHOTFAIL|error:|Executed' "$SHOT_ROOT/.run/ios-shots.log" | sort -u | head -40
