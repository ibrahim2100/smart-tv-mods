#!/bin/bash
# The lights settings of a TCL TV (Smart Life / Tuya), kept OUTSIDE this repository in ~/.albrhi/ (chmod 600).
#   ./tcl-lights.sh <ip:port> push      send ~/.albrhi/lights-import.json to the TV (it imports it and deletes the file there)
#   ./tcl-lights.sh backup              encrypted copy of ~/.albrhi/lights-import.json and tuya-devices.json (asks for a passphrase)
#   ./tcl-lights.sh restore <file>      decrypts such a backup back into ~/.albrhi/ (asks for the passphrase)
# Make the files with ../tools/tuya-keys.py. Never commit them: they hold your device keys and cloud credentials.
cd "$(dirname "$0")" || exit 1
H="$HOME/.albrhi"
if [ "$1" = backup ]; then
  [ -f "$H/lights-import.json" ] || { echo "no $H/lights-import.json: run ../tools/tuya-keys.py first"; exit 1; }
  mkdir -p "$H/backup"; chmod 700 "$H/backup"
  OUT="$H/backup/lights-$(date +%Y%m%d).tar.enc"
  tar czf - -C "$H" lights-import.json $( [ -f "$H/tuya-devices.json" ] && echo tuya-devices.json ) | openssl enc -aes-256-cbc -pbkdf2 -salt -out "$OUT" || exit 1
  chmod 600 "$OUT"; echo "saved: $OUT (keep the passphrase: there is no way to recover it)"; exit 0
fi
if [ "$1" = restore ]; then
  [ -f "$2" ] || { echo "usage: ./tcl-lights.sh restore <backup file>"; exit 2; }
  mkdir -p "$H"; chmod 700 "$H"
  openssl enc -d -aes-256-cbc -pbkdf2 -in "$2" | tar xzf - -C "$H" && chmod 600 "$H"/lights-import.json "$H"/tuya-devices.json 2>/dev/null && echo "restored into $H"; exit 0
fi
DEV="$1"; [ "$2" = push ] && [ -n "$DEV" ] || { sed -n '2,7p' "$0" | sed 's/^# \{0,1\}//'; exit 2; }
[ -f "$H/lights-import.json" ] || { echo "no $H/lights-import.json: run ../tools/tuya-keys.py first"; exit 1; }
A() { adb -s "$DEV" shell "$@" | tr -d '\r'; }
adb connect "$DEV" >/dev/null 2>&1
[ "$(A getprop ro.product.manufacturer)" = "TCL" ] || { echo "Only for TCL TVs. Nothing was changed."; exit 1; }
adb -s "$DEV" push "$H/lights-import.json" /sdcard/Android/data/com.albrhi.tvwidget/files/import/lights.json | tail -1
A "am force-stop com.albrhi.tvwidget; sleep 1; input keyevent KEYCODE_HOME; sleep 6; echo left in import folder: [\$(ls /sdcard/Android/data/com.albrhi.tvwidget/files/import/)]"
./tcl-rebind.sh "$DEV"
