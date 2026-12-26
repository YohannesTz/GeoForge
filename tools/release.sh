#!/usr/bin/env bash
# Builds the signed release APK and publishes it as a GitHub release, which the app's update check picks up.
#
#   tools/release.sh            build, verify, then publish v<versionName> with docs/releases/<versionName>.md as notes
#   tools/release.sh --dry-run  build and verify only
#
# Needs keystore.properties (release signing), the GitHub CLI logged in (gh auth login), and a clean, pushed master.
set -euo pipefail
cd "$(dirname "$0")/.."

DRY=0
[ "${1:-}" = "--dry-run" ] && DRY=1
REPO="YohannesTz/GeoForge"

VERSION=$(sed -n 's/.*?: "\([0-9][0-9.]*\)".*/\1/p' app/build.gradle.kts | head -1)
CODE=$(sed -n 's/.*?.toInt() ?: \([0-9]*\).*/\1/p' app/build.gradle.kts | head -1)
[ -n "$VERSION" ] && [ -n "$CODE" ] || { echo "Couldn't read versionName/versionCode from app/build.gradle.kts"; exit 1; }
TAG="v$VERSION"
NOTES="docs/releases/$VERSION.md"
APK="dist/GeoForge-$VERSION.apk"
echo "GeoForge $VERSION ($CODE)"

[ -f keystore.properties ] || { echo "keystore.properties is missing: the APK would be unsigned"; exit 1; }
[ -f "$NOTES" ] || { echo "Write the release notes first: $NOTES"; exit 1; }
if [ $DRY = 0 ]; then
    [ -z "$(git status --porcelain)" ] || { echo "Commit your changes first"; exit 1; }
    [ "$(git rev-parse --abbrev-ref HEAD)" = master ] || { echo "Release from master"; exit 1; }
    git fetch -q origin master
    [ "$(git rev-parse HEAD)" = "$(git rev-parse origin/master)" ] || { echo "Push master first"; exit 1; }
    ! gh release view "$TAG" -R "$REPO" >/dev/null 2>&1 || { echo "$TAG is already released: bump the version"; exit 1; }
fi

# The build needs JDK 17.
if [ -z "${JAVA_HOME:-}" ] || ! "$JAVA_HOME/bin/java" -version 2>&1 | grep -q '"17'; then
    JAVA_HOME=$(/usr/libexec/java_home -v 17 2>/dev/null || ls -d /opt/homebrew/Cellar/openjdk@17/*/libexec/openjdk.jdk/Contents/Home 2>/dev/null | tail -1)
    export JAVA_HOME
fi
./gradlew clean testReleaseUnitTest assembleRelease --console=plain -q

BT=$(ls -d "${ANDROID_HOME:-$HOME/Library/Android/sdk}"/build-tools/* | sort -V | tail -1)
OUT=app/build/outputs/apk/release/app-release.apk
"$BT/apksigner" verify "$OUT"
"$BT/zipalign" -c -P 16 4 "$OUT"
BADGE=$("$BT/aapt2" dump badging "$OUT" | grep "^package:")
echo "$BADGE" | grep -q "versionCode='$CODE' versionName='$VERSION'" || { echo "APK version mismatch: $BADGE"; exit 1; }
mkdir -p dist
cp "$OUT" "$APK"
echo "Built $APK ($(stat -f %z "$APK" 2>/dev/null || stat -c %s "$APK") bytes)"

if [ $DRY = 1 ]; then echo "Dry run: not published"; exit 0; fi
gh release create "$TAG" "$APK" -R "$REPO" --target master --title "GeoForge $VERSION" --notes-file "$NOTES" --latest
echo "Published $TAG. Installed apps offer it on their next start."
