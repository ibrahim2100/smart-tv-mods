#!/bin/bash
# Re-binds Albrhi Home's accessibility service (the one that sees the remote's special buttons) on a TCL TV.
#   ./tcl-rebind.sh <ip:port>
# Android stops binding the service after the app is updated or force-stopped. This switches it off and on again
# (only the two accessibility settings), up to 4 times, and says whether it is bound. The app also tries to do this by
# itself a few seconds after it starts, if it was granted WRITE_SECURE_SETTINGS (./tcl-install.sh --accessibility).
cd "$(dirname "$0")" || exit 1
DEV="${1:-${ADB_DEVICE:-}}"
[ -n "$DEV" ] || { sed -n '2,6p' "$0" | sed 's/^# \{0,1\}//'; exit 2; }
SVC=com.albrhi.tvwidget/com.albrhi.tvwidget.ControlService
A() { adb -s "$DEV" shell "$@" | tr -d '\r'; }
bound() { A "dumpsys accessibility 2>/dev/null | grep -c 'Bound services:{Service\[label=Albrhi'" | tail -1; }
adb connect "$DEV" >/dev/null 2>&1
[ "$(A getprop ro.product.manufacturer)" = "TCL" ] || { echo "Only for TCL TVs. Nothing was changed."; exit 1; }
if [ "$(bound)" = 1 ]; then echo "already bound: nothing to do"; exit 0; fi
A "input keyevent KEYCODE_HOME; sleep 4" >/dev/null      # the service binds only while the app process runs
for i in 1 2 3 4; do
  A "settings put secure enabled_accessibility_services ''; sleep 1; settings put secure enabled_accessibility_services $SVC; settings put secure accessibility_enabled 1; sleep 5" >/dev/null
  if [ "$(bound)" = 1 ]; then echo "bound (try $i): the remote buttons work again"; exit 0; fi
done
echo "still not bound after 4 tries: open the app once, or check Settings > Accessibility"; exit 1
