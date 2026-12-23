#!/usr/bin/env bash
# Take screenshots of the NEXUS interface with sample data, on the running emulator.
set -u
P=com.ivarna.fluxlinux
T=/data/data/$P/files/usr/tmp
mkdir -p shots
adb root; sleep 5; adb wait-for-device
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure immersive_mode_confirmations confirmed
adb install --abi arm64-v8a -g "$1" || exit 1
printf '%s\n' "thunar.desktop	Gestor de archivos Thunar	System;FileManager;	false" \
  "xfce4-terminal.desktop	Terminal de Xfce	System;TerminalEmulator;	false" \
  "org.xfce.mousepad.desktop	Mousepad	Utility;TextEditor;	false" \
  "org.xfce.ristretto.desktop	Visor de imágenes Ristretto	Graphics;Viewer;RasterGraphics;	false" \
  "org.xfce.Parole.desktop	Reproductor Parole	AudioVideo;Video;	false" \
  "xfce-display-settings.desktop	Pantalla	Settings;HardwareSettings;	false" >apps.tsv
printf '%s\n' "0x01	thunar.Thunar	1	Descargas - Thunar" "0x02	xfce4-terminal.Xfce4-terminal	0	Terminal" >win.tsv
: >empty.tsv
adb shell mkdir -p $T
adb push apps.tsv $T/nexus-apps.tsv; adb push empty.tsv $T/nexus-windows.tsv
adb shell "mkfifo $T/nexus-cmd; U=\$(stat -c %u /data/data/$P); chown -R \$U:\$U /data/data/$P/files; restorecon -RF /data/data/$P/files"
adb shell "nohup sh -c 'cat <>$T/nexus-cmd >$T/cmdlog' >/dev/null 2>&1 &"
adb logcat -c
adb shell am start -n $P/com.termux.x11.MainActivity
sleep 14
shot() { adb exec-out screencap -p >"shots/$1.png"; }
node() { # tap the element whose text or description is $1
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1
  local c
  c=$(adb shell cat /sdcard/u.xml | python3 -c '
import re,sys
for n in re.findall(r"<node[^>]*>",sys.stdin.read()):
    if any(re.search(a+"=\""+re.escape(sys.argv[1])+"\"",n) for a in ("text","content-desc")):
        b=list(map(int,re.findall(r"\d+",re.search(r"bounds=\"([^\"]*)\"",n).group(1))))
        print((b[0]+b[2])//2,(b[1]+b[3])//2);break' "$1")
  [ -n "$c" ] || { echo "NOT FOUND: $1"; return 1; }
  adb shell input tap $c; sleep 2
}
shot 1-inicio
node "Todas las apps"; shot 2-lanzador
node "Instalar más"; shot 3-instalar
adb shell input keyevent BACK; sleep 1
node "Panel rápido"; shot 4-panel
adb shell input keyevent BACK; sleep 1
adb push win.tsv $T/nexus-windows.tsv; sleep 2; shot 5-inicio-abiertas
node "Terminal"; sleep 1; shot 6-app
node "Dividir pantalla"; shot 7-dividir
adb shell input keyevent BACK; sleep 1
node "Modo PC"; sleep 2; shot 8-pc
adb shell cat $T/cmdlog | tee shots/comandos.txt
adb shell cat $T/nexus-mode | tee -a shots/comandos.txt
{ adb shell ls -laZ $T; adb logcat -d | grep "avc:" | grep -E "nexus|fluxlinux|fifo"; adb shell cat $T/nexus-queue; adb shell "su \$(stat -c %u /data/data/$P) sh -c 'mkfifo $T/f2 && ls -laZ $T/f2'"; } >shots/fifo.txt 2>&1
adb logcat -d | grep -E "AndroidRuntime|FATAL|NEXUS|Nexus|MainActivity" | tail -60 >shots/log.txt
adb shell wm density >>shots/log.txt; adb shell wm size >>shots/log.txt
exit 0
