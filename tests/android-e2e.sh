#!/bin/bash
# Усередині емулятора (GitHub Actions): ставить APK і перевіряє нагадування із заблокованим екраном.
set -x
PK=io.github.bispalov.myday
adb install -r "$APK" || exit 1
for i in $(seq 1 30); do adb shell input keyevent 3; sleep 2; adb shell dumpsys activity activities | grep -i topResumedActivity | grep -qi launcher && break; done
adb logcat -c
adb shell pm grant $PK android.permission.POST_NOTIFICATIONS
# тест не має переходити через північ
case $(date -u +%H) in 22|23|00|01) adb shell cmd alarm set-timezone Asia/Tokyo;; esac
adb shell am start -n $PK/.MainActivity
sleep 12
timeout 1300 node tests/android-e2e.js > e2e.out 2>&1; echo "exit=$?" >> e2e.out
adb logcat -d | grep -iE "Capacitor|chromium|Console|FATAL|AndroidRuntime|AlertService|myday" | tail -300 > logcat.out
cat e2e.out
grep -q "^exit=0" e2e.out
