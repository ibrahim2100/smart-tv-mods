#!/bin/bash
# Installs Albrhi Home on an Android TV / Google TV from this computer, using the newest published release.
#   ./install.sh <ip:port> [--apk FILE] [--beta] [--accessibility] [--layout FILE]
#
# What it does, and nothing more: downloads the release APK from GitHub (checking its SHA-256 against the release's
# manifest), installs it BESIDE your TV's own launcher, and grants the permissions the app asks for (overlay, install
# packages, usage stats, notifications, location for the weather).
# It does NOT make Albrhi Home the default Home, does NOT disable any app, and changes no other setting.
# --accessibility also grants WRITE_SECURE_SETTINGS, so the app can switch its own remote-button service on (needed for custom
# remote buttons); without it you can turn that service on yourself in Settings > Accessibility.
# --layout FILE hands a settings file (see docs/AI-INSTALL.md) to the app: which services are on, the look, prayer method, and so on.
# Needs: adb, curl, python3, and "Wireless debugging" or "USB debugging" turned on in the TV's Developer options.
set -euo pipefail
DEV="${1:-${ADB_DEVICE:-}}"; shift || true
APKFILE=""; BETA=0; ACCESS=0; LAYOUT=""
while [ $# -gt 0 ]; do
  case "$1" in --apk) APKFILE="${2:?}"; shift ;; --beta) BETA=1 ;; --accessibility) ACCESS=1 ;; --layout) LAYOUT="${2:?}"; shift ;; *) echo "unknown option $1"; exit 2 ;; esac
  shift
done
[ -n "$DEV" ] || { sed -n '2,14p' "$0" | sed 's/^# \{0,1\}//'; exit 2; }
APP=com.albrhi.tvwidget
A() { adb -s "$DEV" shell "$@" | tr -d '\r'; }
adb connect "$DEV" >/dev/null 2>&1 || true
[ "$(A getprop ro.build.characteristics 2>/dev/null)" != "" ] || { echo "cannot reach $DEV with adb"; exit 1; }
echo "TV: $(A getprop ro.product.manufacturer) $(A getprop ro.product.model), Android $(A getprop ro.build.version.release) (API $(A getprop ro.build.version.sdk))"

if [ -z "$APKFILE" ]; then
  TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
  echo "==> finding the newest release"
  python3 - "$BETA" "$TMP" <<'PY'
import json, sys, urllib.request, re
beta, tmp = sys.argv[1] == "1", sys.argv[2]
rels = json.load(urllib.request.urlopen("https://api.github.com/repos/ibrahim2100/smart-tv-mods/releases?per_page=20"))
def key(r): return tuple(int(x) for x in re.match(r"tv-v(\d+)\.(\d+)\.(\d+)", r["tag_name"]).groups())
ok = [r for r in rels if r["tag_name"].startswith("tv-v") and not r["draft"] and (beta or not r["prerelease"])]
if not ok: sys.exit("no published release yet: build it yourself (see google-tv/README.md) or pass --apk FILE")
r = max(ok, key=key)
assets = {a["name"]: a["browser_download_url"] for a in r["assets"]}
man = json.load(urllib.request.urlopen(assets["manifest.json"]))
open(tmp + "/manifest.json", "w").write(json.dumps(man))
open(tmp + "/apk.url", "w").write(assets[man["apk"]])
print("    " + man["version"] + (" (beta)" if r["prerelease"] else ""))
PY
  APKFILE="$TMP/$(python3 -c "import json;print(json.load(open('$TMP/manifest.json'))['apk'])")"
  curl -fsSL -o "$APKFILE" "$(cat "$TMP/apk.url")"
  WANT="$(python3 -c "import json;print(json.load(open('$TMP/manifest.json'))['sha256'])")"
  GOT="$(shasum -a 256 "$APKFILE" | cut -d' ' -f1)"
  [ "$WANT" = "$GOT" ] || { echo "SHA-256 does not match the release manifest: not installing"; exit 1; }
  echo "    SHA-256 verified"
fi

echo "==> installing"
adb -s "$DEV" install -r "$APKFILE" | tail -1
for p in ACCESS_FINE_LOCATION POST_NOTIFICATIONS DUMP PACKAGE_USAGE_STATS; do A "pm grant $APP android.permission.$p" >/dev/null 2>&1 || true; done
A "appops set $APP SYSTEM_ALERT_WINDOW allow" || true
A "appops set $APP REQUEST_INSTALL_PACKAGES allow" || true
A "appops set $APP GET_USAGE_STATS allow" || true
A "appops set $APP SCHEDULE_EXACT_ALARM allow" >/dev/null 2>&1 || true
if [ "$ACCESS" = 1 ]; then A "pm grant $APP android.permission.WRITE_SECURE_SETTINGS" >/dev/null 2>&1 && echo "    accessibility permission granted"; fi
if [ -n "$LAYOUT" ]; then
  [ -f "$LAYOUT" ] || { echo "no such file: $LAYOUT"; exit 1; }
  python3 -c "import json,sys; json.load(open(sys.argv[1]))" "$LAYOUT" || { echo "$LAYOUT is not valid JSON"; exit 1; }
  echo "==> handing over your settings"
  # the app must create its own hand-over folder (one made by adb is invisible to it), so open it and wait for the folder
  A "am start -n $APP/.HomeActivity" >/dev/null
  for i in $(seq 1 40); do [ "$(A "[ -d /sdcard/Android/data/$APP/files/import ] && echo yes")" = "yes" ] && break; sleep 1; done
  if adb -s "$DEV" push "$LAYOUT" "/sdcard/Android/data/$APP/files/import/layout.json" >/dev/null 2>&1; then
    A "am force-stop $APP"; sleep 1
    A "am start -n $APP/.HomeActivity" >/dev/null; sleep 8
    if [ "$(A "[ -f /sdcard/Android/data/$APP/files/import/layout.json ] && echo left")" = "left" ]; then echo "    WARNING: the app did not pick the settings up; set them from Quick settings instead"; else echo "    settings applied"; fi
  else
    echo "    WARNING: could not hand the settings over; set them from Quick settings instead"
  fi
fi
echo "==> permission check (the app shows the same list in Quick settings > Permissions)"
for op in SYSTEM_ALERT_WINDOW REQUEST_INSTALL_PACKAGES GET_USAGE_STATS; do echo "    $op: $(A "appops get $APP $op" | head -1)"; done
echo "==> done. Open it: adb -s $DEV shell am start -n $APP/.HomeActivity"
echo "    Your TV's own Home is unchanged. Making Albrhi Home the default Home is a separate, deliberate step (see google-tv/README.md)."
