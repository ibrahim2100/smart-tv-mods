#!/bin/bash
# Unit tests for the parts of the app that need no Android (version rules, service states, update decisions, prayer maths).
# No libraries and no device: javac plus a plain main. Exit code 1 if any check fails.
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17}"
export PATH="$JAVA_HOME/bin:$PATH"
OUT=build/tests
rm -rf "$OUT" && mkdir -p "$OUT"
P=src/com/albrhi/tvwidget
javac --release 8 -Xlint:-options -d "$OUT" $P/Version.java $P/ServiceState.java $P/UpdateLogic.java $P/PrayerTimes.java $P/Adb.java $P/GrantCommands.java tests/TestMain.java
java -cp "$OUT" com.albrhi.tvwidget.TestMain
