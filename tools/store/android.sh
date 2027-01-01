#!/usr/bin/env bash
# Runs on the CI emulator. $1 phone or tablet: store screenshots from the debug build, then checks the release build.
set -x
KIND="$1"; P=org.unihub.app; BAD=0
. tools/store/shots.sh
mkdir -p shots
A() { adb "$@" < /dev/null; }
A install -r app-debug.apk || exit 1
A shell pm grant $P android.permission.POST_NOTIFICATIONS
A shell appops set $P SCHEDULE_EXACT_ALARM allow
A shell settings put global sysui_demo_allowed 1
A shell am broadcast -a com.android.systemui.demo -e command enter
A shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0941
A shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false
A shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false
A shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4
for L in en ar; do
  A shell am force-stop $P
  python3 tools/store/sample.py android $L > ab.xml
  A push ab.xml /data/local/tmp/ab.xml; A shell chmod 644 /data/local/tmp/ab.xml
  A shell run-as $P mkdir -p shared_prefs
  A shell run-as $P cp /data/local/tmp/ab.xml shared_prefs/ab.xml
  while IFS='|' read -r n tab path q look; do
    A shell am force-stop $P
    X=(--ez acceptTerms true --ez noSplash true)
    [ "$tab" = @ ] && { tab=lectures; path=; }
    [ -n "$tab" ] && X+=(--es startTab "$tab"); [ -n "$path" ] && X+=(--es startPath "$path")
    [ -n "$q" ] && X+=(--es startQuery "$q"); [ -n "$look" ] && X+=(--ei appearance "$look")
    A shell am start -n $P/.MainActivity "${X[@]}"
    sleep 17
    adb exec-out screencap -p > "shots/$KIND-$L-$n.png" < /dev/null
  done <<< "$SCREENS"
done
A logcat -d -s AndroidRuntime:E > "shots/$KIND-crash-debug.txt"; A logcat -c
# the real (shrunk) store build
A uninstall $P; A install app-release.apk || exit 1
ui() { for i in 1 2 3 4; do A shell rm -f /sdcard/u.xml; A shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; A shell cat /sdcard/u.xml > u.xml && [ -s u.xml ] && break; sleep 2; done; }
open() { A shell am force-stop $P; A shell am start -n $P/.MainActivity --ez acceptTerms true --ez noSplash true "$@"; sleep 14; }
ok() { echo "ok    $1"; }; bad() { echo "BAD   $1"; BAD=1; }
A shell am start -n $P/.MainActivity; sleep 14; adb exec-out screencap -p > "shots/$KIND-real-terms.png" < /dev/null
for q in donate download photoshoot; do
  case $q in donate) p=/apps/donate;; download) p=/apps/download;; *) p=/guides/news;; esac
  open --es startPath $p; ui; adb exec-out screencap -p > "shots/$KIND-real-$q.png" < /dev/null
  grep -qiE "paypal|cliq|\.apk|github" u.xml && bad "$p shows payment or download links" || ok "$p is clean"
done
open --es startTab search --es startQuery "'Cryptography and Network Security'"; ui; adb exec-out screencap -p > "shots/$KIND-real-skip.png" < /dev/null
grep -q "6th Edition" u.xml && bad "a left-out book is listed" || ok "left-out books are hidden"
open --es startTab more; for i in 1 2 3 4 5 6 7 8; do ui; grep -qiE "paypal|cliq|Request a material" u.xml && { bad "More shows a hidden row"; break; }; A shell input swipe 400 1100 400 400 300; sleep 1; done
adb exec-out screencap -p > "shots/$KIND-real-more.png" < /dev/null
open --es startTab home; adb exec-out screencap -p > "shots/$KIND-real-home.png" < /dev/null
[ -n "$(A shell pidof $P)" ] && ok "running" || bad "not running"
A logcat -d -s AndroidRuntime:E > "shots/$KIND-crash-release.txt"
for f in shots/$KIND-crash-*.txt; do grep -q "FATAL" "$f" && bad "crash in $f" || ok "no crash in $f"; done
[ $BAD = 0 ] && echo "ALL GOOD" || echo "SOMETHING IS WRONG"
exit $BAD
