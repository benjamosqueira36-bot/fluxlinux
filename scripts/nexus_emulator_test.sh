#!/usr/bin/env bash
# Install an APK on the running emulator, go through onboarding and check that the host starts.
# Usage: nexus_emulator_test.sh <apk> <applicationId>
set -u
APK=$1 PKG=$2
adb root; sleep 5; adb wait-for-device
adb shell getprop ro.product.cpu.abilist
adb shell settings put global hide_error_dialogs 1
adb install --abi arm64-v8a -g "$APK" || exit 1
adb logcat -c
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 15
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml; }
tap() { # text
  local c
  c=$(dump | python3 -c '
import re,sys
t=sys.argv[1]
for n in re.findall(r"<node[^>]*>",sys.stdin.read()):
    m=re.search(r"text=\"([^\"]*)\"",n)
    if m and (m.group(1)==t or (t.endswith("*") and m.group(1).startswith(t[:-1]))):
        b=list(map(int,re.findall(r"\d+",re.search(r"bounds=\"([^\"]*)\"",n).group(1))))
        print((b[0]+b[2])//2,(b[1]+b[3])//2);break' "$1")
  [ -n "$c" ] || return 1
  echo "tap '$1' at $c"; adb shell input tap $c; sleep 4
}
MARK=/data/data/$PKG/files/home/.fluxlinux/setup_termux.done
consent=
for i in $(seq 1 15); do
  [ -n "$consent" ] || { tap "I understand*" && consent=1; }
  tap "Wait"; tap "Close app"
  tap "Initialize Host" && break
  tap "Get Started" || tap "Continue" || tap "Next" || tap "Skip" || dump | grep -o 'text="[^"]\+"' | head -20
done
rc=1
for i in $(seq 1 40); do
  if adb shell "[ -f $MARK ]"; then rc=0; break; fi
  adb logcat -d | grep -qE "prepareHost ok=false" && break
  sleep 5
done
sleep 3
echo "=== host setup rc=$rc"
adb logcat -d -s TerminalLauncher BootstrapInstaller HostScriptDeployer TermuxHostPaths AndroidRuntime:E linker | tail -60
echo "=== screen"; dump | grep -o 'text="[^"]\+"' | head -30
exit $rc
