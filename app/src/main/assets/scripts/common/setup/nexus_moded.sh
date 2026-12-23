#!/bin/sh
# nexus_moded.sh - NEXUS tablet/PC mode for the XFCE guest session.
# The X11 activity writes "tablet" or "pc" to /tmp/nexus-mode; this script,
# autostarted in the session, adapts panel, icons and windows to it.
MODE_FILE="${NEXUS_MODE_FILE:-/tmp/nexus-mode}"
STATE_DIR="${XDG_CONFIG_HOME:-$HOME/.config}/nexus"
PC_STATE="$STATE_DIR/pc-values"
P=/panels/panel-1
mkdir -p "$STATE_DIR"
command -v xfconf-query >/dev/null 2>&1 || exit 0

# channel|property|type|tablet value|PC value when none was set
SETTINGS="xfce4-panel|$P/size|uint|48|25
xfce4-panel|$P/icon-size|uint|32|16
xfce4-panel|$P/position|string|p=8;x=0;y=0|p=6;x=0;y=0
xfce4-desktop|/desktop-icons/single-click|bool|true|false
xfce4-desktop|/desktop-icons/icon-size|uint|72|48
thunar|/misc-single-click|bool|true|false
xfwm4|/general/borderless_maximize|bool|true|true"

put() { xfconf-query -c "$1" -p "$2" -n -t "$3" -s "$4" >/dev/null 2>&1; }

apply() {
  # Keep the user's own PC values before the first change to tablet mode.
  if [ "$1" = tablet ] && [ ! -e "$PC_STATE" ]; then
    echo "$SETTINGS" | while IFS='|' read -r c p t _ d; do
      v=$(xfconf-query -c "$c" -p "$p" 2>/dev/null) || v=$d
      echo "$c|$p|$t|${v:-$d}"
    done >"$PC_STATE"
  fi
  if [ "$1" = tablet ]; then
    echo "$SETTINGS" | while IFS='|' read -r c p t v _; do put "$c" "$p" "$t" "$v"; done
  elif [ -e "$PC_STATE" ]; then
    while IFS='|' read -r c p t v; do put "$c" "$p" "$t" "$v"; done <"$PC_STATE"
    rm -f "$PC_STATE"
  fi
}

read_mode() { m=; read -r m <"$MODE_FILE" 2>/dev/null; [ "$m" = pc ] || [ "$m" = tablet ] || m=; }

# In tablet mode, open normal windows maximized (dialogs keep their size).
maximizer() {
  seen=" "
  xprop -root -spy _NET_CLIENT_LIST 2>/dev/null | while read -r line; do
    ids=$(echo "${line#*#}" | tr ',' ' ')
    read_mode
    for id in $ids; do
      case "$seen" in *" $id "*) continue ;; esac
      seen="$seen$id "
      [ "$m" = tablet ] || continue
      info=$(xprop -id "$id" _NET_WM_WINDOW_TYPE WM_TRANSIENT_FOR 2>/dev/null)
      case "$info" in *"window id"*|*_DIALOG*|*_DESKTOP*|*_DOCK*|*_UTILITY*|*_SPLASH*) continue ;; esac
      wmctrl -i -r "$id" -b add,maximized_vert,maximized_horz 2>/dev/null
    done
  done
}

sleep "${NEXUS_START_DELAY:-3}" # let the panel load its settings first
last=
maxpid=
trap '[ -n "$maxpid" ] && kill "$maxpid" 2>/dev/null; exit 0' INT TERM
while xprop -root _NET_SUPPORTING_WM_CHECK >/dev/null 2>&1 || ! command -v xprop >/dev/null 2>&1; do
  read_mode
  if [ -n "$m" ] && [ "$m" != "$last" ]; then
    apply "$m"
    last=$m
  fi
  # The tools may still be installing on the first start.
  if [ -z "$maxpid" ] && command -v wmctrl >/dev/null 2>&1 && command -v xprop >/dev/null 2>&1; then
    maximizer &
    maxpid=$!
  fi
  sleep 2
done
