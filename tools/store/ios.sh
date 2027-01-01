#!/usr/bin/env bash
# Store screenshots on the booted simulator, run from ios/. $1 iphone or ipad
KIND="$1"; P=org.unihub.app; BAD=0
. ../tools/store/shots.sh
mkdir -p shots
xcrun simctl boot "$UDID" 2>/dev/null; xcrun simctl bootstatus "$UDID" -b
xcrun simctl status_bar "$UDID" override --time 9:41 --dataNetwork wifi --wifiBars 3 --cellularBars 4 --batteryState charged --batteryLevel 100
xcrun simctl install "$UDID" build/Build/Products/Debug-iphonesimulator/ASUBank.app
run() { # name, wait, args...
  local n=$1 w=$2; shift 2
  xcrun simctl terminate "$UDID" $P 2>/dev/null
  xcrun simctl launch "$UDID" $P "$@" < /dev/null
  sleep "$w"; xcrun simctl io "$UDID" screenshot "shots/$n.png" < /dev/null
  # the shared Mac is sometimes slow to start the app: an all white picture is small, so wait and take it again
  for w in 6 15 30; do
    [ "$(stat -f%z "shots/$n.png")" -gt 120000 ] && break
    echo "white $n, again in $w s"; sleep "$w"; xcrun simctl io "$UDID" screenshot "shots/$n.png" < /dev/null
  done
  [ "$(stat -f%z "shots/$n.png")" -gt 120000 ] || { echo "BAD   $n stays white"; BAD=1; }
  xcrun simctl spawn "$UDID" launchctl list < /dev/null | grep -q "$P" && echo "ok    $n" || { echo "BAD   $n: the app stopped"; BAD=1; }
}
run $KIND-real-terms 25
for L in en ar; do
  ARGS=(); while IFS= read -r l; do ARGS+=("$l"); done < <(python3 ../tools/store/sample.py ios $L)
  while IFS='|' read -r n tab path q look; do
    [ "$tab" = @ ] && tab=home; X=(); [ -n "$tab" ] && X+=(-startTab "$tab"); [ -n "$path" ] && X+=(-startPath "$path"); [ -n "$q" ] && X+=(-startQuery "$q"); [ -n "$look" ] && X+=(-ab.appearance "$look")
    run "$KIND-$L-$n" 12 "${ARGS[@]}" "${X[@]}"
  done <<< "$SCREENS"
done
B=(-ab.terms.accepted.v2 YES -noSplash YES)
run $KIND-real-donate 7 "${B[@]}" -startTab home -startPath /apps/donate
run $KIND-real-download 7 "${B[@]}" -startTab home -startPath /apps/download
run $KIND-real-news 9 "${B[@]}" -startTab home -startPath /guides/news
run $KIND-real-more 7 "${B[@]}" -startTab more
run $KIND-real-skip 14 "${B[@]}" -startTab search -startQuery "Cryptography and Network Security"
run $KIND-real-account 7 "${B[@]}" -startTab chat
[ $BAD = 0 ] && echo "ALL GOOD" || echo "SOMETHING IS WRONG"
exit $BAD
