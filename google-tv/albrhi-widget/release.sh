#!/bin/bash
# Prepares a release of the Google TV app, and publishes it to GitHub Releases only when you ask.
#   ./release.sh                    dry run: tests, build, checks, dist/ with the APK and manifest.json (publishes nothing)
#   ./release.sh --publish          the same, then (after you type "yes") creates the GitHub release tv-vX.Y.Z
#   --mandatory                     marks the update as required (the app keeps reminding until it is installed)
#   --notes FILE                    release notes (default: release-notes/<version>.txt, one change per line)
#
# The version is the one in VERSION (x.y.z, or x.y.z-beta.N for a pre-release: those reach only the beta channel).
# The release is signed HERE, with your own debug.keystore: the key never goes to GitHub. The same key must sign every
# release, or Android refuses to update the installed app.
set -euo pipefail
cd "$(dirname "$0")"
PUBLISH=0; MANDATORY=false; NOTES=""
while [ $# -gt 0 ]; do
  case "$1" in
    --publish) PUBLISH=1 ;;
    --mandatory) MANDATORY=true ;;
    --notes) NOTES="${2:?--notes needs a file}"; shift ;;
    *) sed -n '2,12p' "$0" | sed 's/^# \{0,1\}//'; exit 2 ;;
  esac
  shift
done
VER="$(tr -d ' \n\r' < VERSION)"
TAG="tv-v$VER"
PRE=false; case "$VER" in *-*) PRE=true ;; esac
[ -n "$NOTES" ] || NOTES="release-notes/$VER.txt"
[ -f "$NOTES" ] || { echo "no release notes: write $NOTES (one change per line) or pass --notes FILE"; exit 1; }

echo "==> tests"; ./tests.sh
echo "==> build $VER"; ./build.sh >/dev/null
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17}"; export PATH="$JAVA_HOME/bin:$PATH"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"; BT="$SDK/build-tools/${BT_VERSION:-34.0.0}"
"$BT/apksigner" verify --print-certs albrhi-widget.apk | sed -n '1,2p;/SHA-256/p' | sed 's/^/    /'
GOT="$("$BT/aapt2" dump badging albrhi-widget.apk | sed -n "s/.*versionName='\([^']*\)'.*/\1/p" | head -1)"
[ "$GOT" = "$VER" ] || { echo "APK says $GOT but VERSION says $VER"; exit 1; }

rm -rf dist && mkdir dist
APK="albrhi-widget-$VER.apk"
cp albrhi-widget.apk "dist/$APK"
cp albrhi-widget.apk dist/albrhi-home.apk       # the same file under a fixed name, so releases/latest/download/albrhi-home.apk is a stable short link
SHA="$(shasum -a 256 "dist/$APK" | cut -d' ' -f1)"
SIZE="$(wc -c < "dist/$APK" | tr -d ' ')"
python3 - "$VER" "$APK" "$SHA" "$SIZE" "$MANDATORY" "$PRE" "$NOTES" > dist/manifest.json <<'PY'
import json, sys
ver, apk, sha, size, mandatory, pre, notes = sys.argv[1:8]
major, minor, patch = (int(x) for x in ver.split("-")[0].split("."))
print(json.dumps({
    "version": ver, "versionCode": major * 10000 + minor * 100 + patch, "minSdk": 26,
    "channel": "beta" if pre == "true" else "stable", "mandatory": mandatory == "true",
    "apk": apk, "sha256": sha, "size": int(size),
    "notes": open(notes, encoding="utf-8").read().strip(),
}, ensure_ascii=False, indent=2))
PY
echo "==> dist/"; ls -la dist | sed 's/^/    /'; echo "    sha256 $SHA"

if [ "$PUBLISH" != 1 ]; then echo "dry run only. To publish: ./release.sh --publish"; exit 0; fi
command -v gh >/dev/null || { echo "gh (GitHub CLI) is needed to publish"; exit 1; }
git fetch -q origin main
[ -z "$(git status --porcelain -- .)" ] || { echo "uncommitted changes here: commit and push first"; exit 1; }
git merge-base --is-ancestor HEAD origin/main || { echo "HEAD is not on origin/main: push first"; exit 1; }
echo
echo "About to create the PUBLIC GitHub release $TAG (pre-release: $PRE, mandatory: $MANDATORY) with $APK, albrhi-home.apk (same file, fixed name) and manifest.json."
printf 'Type "yes" to publish: '; read -r ANS; [ "$ANS" = yes ] || { echo "cancelled"; exit 1; }
FLAGS=(); [ "$PRE" = true ] && FLAGS+=(--prerelease)
gh release create "$TAG" "dist/$APK" dist/albrhi-home.apk dist/manifest.json --title "Google TV $VER" --notes-file "$NOTES" ${FLAGS[@]+"${FLAGS[@]}"}
echo "published: $TAG"
