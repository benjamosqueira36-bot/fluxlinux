#!/bin/sh
# nexus_moded.sh - Linux side of the NEXUS interface, autostarted in the XFCE session.
#
# The Android interface and this script share $NEXUS_DIR (the guest's /tmp):
#   nexus-mode         "<tablet|pc> <sharp|smooth> <shell|classic>", written by Android
#   nexus-cmd          commands from Android, one per line (FIFO)
#   nexus-queue        the same commands, when Android cannot open the FIFO
#   nexus-apps.tsv     id, name, categories, terminal
#   nexus-windows.tsv  id, class, active, title
NEXUS_DIR="${NEXUS_DIR:-/tmp}"
APP_DIR="${NEXUS_APP_DIR:-/usr/share/applications}"
MODE_FILE="$NEXUS_DIR/nexus-mode"
CMD="$NEXUS_DIR/nexus-cmd"
QUEUE="$NEXUS_DIR/nexus-queue"
APPS="$NEXUS_DIR/nexus-apps.tsv"
WINS="$NEXUS_DIR/nexus-windows.tsv"
STATE_DIR="${XDG_CONFIG_HOME:-$HOME/.config}/nexus"
mkdir -p "$STATE_DIR"

have() { command -v "$1" >/dev/null 2>&1; }
tools() { have wmctrl && have xprop && have xdotool; }
put() { have xfconf-query && xfconf-query -c "$1" -p "$2" -n -t "$3" -s "$4" >/dev/null 2>&1; }

read_mode() {
  mode= quality= shell=
  read -r mode quality shell <"$MODE_FILE" 2>/dev/null
}

apply_mode() {
  read_mode
  if [ "$quality" = smooth ]; then f=1; else f=2; fi
  put xsettings /Gdk/WindowScalingFactor int "$f"
  put xsettings /Gtk/CursorThemeSize int $((f * 24))
  put xfwm4 /general/borderless_maximize bool true
  # Moving or resizing draws only an outline, so windows are not repainted on the way.
  [ "$quality" = smooth ] && o=true || o=false
  put xfwm4 /general/box_move bool $o
  put xfwm4 /general/box_resize bool $o
  put xfwm4 /general/tile_on_move bool true
  if [ "$mode" = tablet ]; then
    put xfce4-desktop /desktop-icons/single-click bool true
    put thunar /misc-single-click bool true
  else
    put xfce4-desktop /desktop-icons/single-click bool false
    put thunar /misc-single-click bool false
  fi
  if [ "$shell" = classic ]; then
    put xfwm4 /general/titleless_maximize bool false
    pgrep -x xfce4-panel >/dev/null 2>&1 || setsid xfce4-panel >/dev/null 2>&1 &
  else
    # The Android bar has the window buttons in tablet mode.
    [ "$mode" = tablet ] && t=true || t=false
    put xfwm4 /general/titleless_maximize bool $t
    # Keep the XFCE panel until the tools that replace it are installed.
    tools && pgrep -x xfce4-panel >/dev/null 2>&1 && xfce4-panel --quit >/dev/null 2>&1
  fi
}

tune_once() {
  [ -e "$STATE_DIR/tuned" ] && return
  put xfwm4 /general/use_compositing bool false
  put xfwm4 /general/show_frame_shadow bool false
  put xfwm4 /general/show_dock_shadow bool false
  put xsettings /Gtk/FontName string "Sans 10"
  put xfwm4 /general/title_font string "Sans Bold 10"
  put thunar /misc-thumbnail-mode string THUNAR_THUMBNAIL_MODE_NEVER
  for v in 3.0 4.0; do
    g="${XDG_CONFIG_HOME:-$HOME/.config}/gtk-$v"
    mkdir -p "$g"
    [ -e "$g/settings.ini" ] || echo "[Settings]" >"$g/settings.ini"
    grep -q gtk-enable-animations "$g/settings.ini" ||
      sed -i '/^\[Settings\]/a gtk-enable-animations=0' "$g/settings.ini"
  done
  : >"$STATE_DIR/tuned"
}

wallpaper() {
  w=/usr/share/backgrounds/nexus-lago.jpg
  [ -r "$w" ] && [ ! -e "$STATE_DIR/wallpaper-set" ] && have xfconf-query || return 0
  xfconf-query -c xfce4-desktop -l 2>/dev/null | grep '/last-image$' | while read -r p; do
    xfconf-query -c xfce4-desktop -p "$p" -s "$w" >/dev/null 2>&1
  done
  : >"$STATE_DIR/wallpaper-set"
}

list_apps() {
  : >"$NEXUS_DIR/.nexus-apps.stamp"
  for f in "$APP_DIR"/*.desktop; do [ -r "$f" ] && echo "$f"; done | tr '\n' '\0' |
    xargs -0 awk '
      function flush() {
        if (id != "" && type == "Application" && !hide && name != "" && run != "")
          printf "%s\t%s\t%s\t%s\n", id, (es != "" ? es : name), cat, term
      }
      FNR == 1 { flush(); id = FILENAME; sub(/.*\//, "", id); name = es = cat = run = type = ""; term = "false"; hide = 0; sec = 0 }
      { sub(/\r$/, "") }
      /^\[/ { sec = ($0 == "[Desktop Entry]"); next }
      !sec { next }
      { k = $0; sub(/ *=.*/, "", k); v = $0; sub(/^[^=]*= */, "", v); gsub(/\t/, " ", v) }
      k == "Name" { name = v }
      k == "Name[es]" { es = v }
      k == "Categories" { cat = v }
      k == "Exec" { run = v }
      k == "Type" { type = v }
      k == "Terminal" { term = v }
      (k == "NoDisplay" || k == "Hidden") && v == "true" { hide = 1 }
      k == "OnlyShowIn" && v !~ /XFCE/ { hide = 1 }
      k == "NotShowIn" && v ~ /XFCE/ { hide = 1 }
      END { flush() }' 2>/dev/null >"$APPS.new" && mv -f "$APPS.new" "$APPS"
}

list_windows() {
  act=$(xprop -root _NET_ACTIVE_WINDOW 2>/dev/null | sed 's/.*# *//;s/,.*//')
  wmctrl -lx 2>/dev/null | awk -v act="$act" '
    function norm(i) { sub(/^0x0*/, "", i); return tolower(i) }
    $2 != "-1" {
      t = $0; sub(/^[^ ]+ +[^ ]+ +[^ ]+ +[^ ]+ ?/, "", t); gsub(/\t/, " ", t)
      printf "%s\t%s\t%d\t%s\n", $1, $3, norm($1) == norm(act), t
    }' >"$WINS.new.$1"
  if cmp -s "$WINS.new.$1" "$WINS"; then rm -f "$WINS.new.$1"; else mv -f "$WINS.new.$1" "$WINS"; fi
}

ok_id() { case "$1" in 0x*) ;; *) return 1 ;; esac; case "${1#0x}" in *[!0-9a-fA-F]* | "") return 1 ;; esac; }

workarea() {
  set -- $(xprop -root _NET_WORKAREA 2>/dev/null | sed 's/.*= *//;s/,/ /g')
  wx=${1:-0} wy=${2:-0} ww=${3:-1280} wh=${4:-800}
}

place() { # id x y w h
  ok_id "$1" || return
  wmctrl -i -r "$1" -b remove,maximized_vert,maximized_horz
  set -- "$@" $(xprop -id "$1" _NET_FRAME_EXTENTS 2>/dev/null | sed -n 's/.*= *//;s/,/ /gp')
  fl=${6:-0} fr=${7:-0} ft=${8:-0} fb=${9:-0}
  wmctrl -i -r "$1" -e "0,$2,$3,$(($4 - fl - fr)),$(($5 - ft - fb))"
}

launch() {
  case "$1" in */* | "") return ;; esac
  f="$APP_DIR/$1"
  [ -r "$f" ] || return
  run=$(awk '/^\[/ { s = ($0 == "[Desktop Entry]") } s && /^Exec *=/ { sub(/^Exec *= */, ""); print; exit }' "$f" |
    sed 's/%%/\x01/g;s/ *%[a-zA-Z]//g;s/\x01/%/g')
  if grep -q '^Terminal *= *true' "$f"; then
    setsid xfce4-terminal -x sh -c "$run" >/dev/null 2>&1 &
  else
    setsid sh -c "$run" >/dev/null 2>&1 &
  fi
}

install_extra() {
  case "$1" in
    firefox) c='sudo apt-get install -y firefox-esr firefox-esr-l10n-es-es' ;;
    office) c='sudo apt-get install -y libreoffice-writer libreoffice-calc libreoffice-impress libreoffice-gtk3 libreoffice-l10n-es' ;;
    gimp) c='sudo apt-get install -y gimp' ;;
    claude) c='sudo apt-get install -y curl; curl -fsSL https://claude.ai/install.sh | bash; for r in ~/.bashrc ~/.zshrc; do [ -e $r ] && ! grep -q .local/bin $r && echo "export PATH=\$HOME/.local/bin:\$PATH" >>$r; done; echo; echo "Para usarlo: abri una terminal nueva y escribi claude"' ;;
    *) return ;;
  esac
  setsid xfce4-terminal --hold -T "Instalando $1" -x sh -c "sudo apt-get update; $c; echo; echo 'Terminado. Ya podes cerrar esta ventana.'" >/dev/null 2>&1 &
}

command_loop() {
  while read -r cmd a b c <&3; do
    case "$cmd" in
      launch) launch "$a" ;;
      open) case "$a" in /*) setsid thunar "$a" >/dev/null 2>&1 & ;; esac ;;
      focus) ok_id "$a" && wmctrl -i -a "$a" ;;
      close) ok_id "$a" && wmctrl -i -c "$a" ;;
      min) ok_id "$a" && xdotool windowminimize "$a" ;;
      max) ok_id "$a" && wmctrl -i -r "$a" -b add,maximized_vert,maximized_horz && wmctrl -i -a "$a" ;;
      restore) ok_id "$a" && wmctrl -i -r "$a" -b remove,maximized_vert,maximized_horz ;;
      split) # left right percent
        case "$c" in '' | *[!0-9]*) c=50 ;; esac
        [ "$c" -lt 25 ] && c=25
        [ "$c" -gt 75 ] && c=75
        workarea
        lw=$((ww * c / 100))
        place "$a" "$wx" "$wy" "$lw" "$wh"
        place "$b" $((wx + lw)) "$wy" $((ww - lw)) "$wh"
        ok_id "$b" && wmctrl -i -a "$b"
        ok_id "$a" && wmctrl -i -a "$a"
        ;;
      desktop) wmctrl -k on ;;
      install) install_extra "$a" ;;
      mode) apply_mode ;;
      refresh) list_apps; list_windows c ;;
    esac
  done
}

# Copies queued commands to the FIFO. Starts only once Android has used the queue.
queue_loop() {
  while :; do
    if [ -s "$QUEUE" ]; then
      mv -f "$QUEUE" "$QUEUE.run" && cat "$QUEUE.run" >&3
    fi
    sleep 0.4
  done
}

watch_windows() {
  while ! tools; do sleep 3; done
  apply_mode
  seen=" "
  list_windows w
  xprop -root -spy _NET_CLIENT_LIST _NET_ACTIVE_WINDOW 2>/dev/null | while read -r line; do
    case "$line" in
      _NET_CLIENT_LIST*)
        read_mode
        for id in $(echo "${line#*#}" | tr ',' ' '); do
          case "$seen" in *" $id "*) continue ;; esac
          seen="$seen$id "
          [ "$mode" = tablet ] || continue
          # Open normal windows maximized; dialogs keep their size.
          info=$(xprop -id "$id" _NET_WM_WINDOW_TYPE WM_TRANSIENT_FOR 2>/dev/null)
          case "$info" in *"window id"* | *_DIALOG* | *_DESKTOP* | *_DOCK* | *_UTILITY* | *_SPLASH*) continue ;; esac
          wmctrl -i -r "$id" -b add,maximized_vert,maximized_horz 2>/dev/null
        done
        ;;
    esac
    list_windows w
  done
}

rm -f "$CMD" "$WINS" "$QUEUE"
mkfifo -m 600 "$CMD" || exit 1
exec 3<>"$CMD"
list_apps
sleep "${NEXUS_START_DELAY:-3}" # let the panel load its settings first
tune_once
apply_mode
wallpaper
command_loop &
p1=$!
watch_windows &
p2=$!
p3=
trap 'kill $p1 $p2 $p3 2>/dev/null; rm -f "$CMD" "$WINS"; exit 0' INT TERM HUP
read_mode
last="$mode $quality $shell"
n=0
# Starting a process is slow under proot, so most turns use only shell built-ins.
while :; do
  sleep 2
  read_mode
  if [ "$mode $quality $shell" != "$last" ]; then last="$mode $quality $shell"; apply_mode; fi
  if [ -z "$p3" ] && [ -s "$QUEUE" ]; then queue_loop & p3=$!; fi
  [ "$APP_DIR" -nt "$NEXUS_DIR/.nexus-apps.stamp" ] && list_apps
  n=$((n + 1))
  [ $((n % 8)) = 0 ] || continue
  have xprop && ! xprop -root _NET_SUPPORTING_WM_CHECK >/dev/null 2>&1 && break
  tools && list_windows p # titles change without an event
done
kill $p1 $p2 $p3 2>/dev/null
rm -f "$CMD" "$WINS"
