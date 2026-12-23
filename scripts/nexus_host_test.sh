#!/usr/bin/env bash
# Run setup_termux.sh with the packaged host binaries on an arm64 Linux machine, inside the
# termux-docker image (Android linker and libc). Same environment as HostCommandBuilder.kt.
# Usage: nexus_host_test.sh <applicationId>   (after assemble_bootstrap.py)
set -eu
PKG=$1
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
W=$(mktemp -d)
F="$W/files" N="$W/lib"
mkdir -p "$F/home" "$N"
tar -xf "$ROOT/native/bootstrap/$PKG/bootstrap.tar" -C "$F"
[ -d "$F/usr" ] || { find "$F" -maxdepth 5; exit 1; }
cp "$ROOT/native/bootstrap/$PKG/jniLibs/arm64-v8a/"*.so "$N/"
grep -rlI "/data/data/com.termux" "$F/usr/bin" "$F/usr/etc" "$F/usr/share" "$F/usr/lib/python3.14/site-packages/proot_distro" 2>/dev/null \
  | xargs -r sed -i "s#/data/data/com\.termux#/data/data/$PKG#g"
mkdir -p "$F/usr/libexec/termux-x11" "$F/usr/tmp" "$F/proot-tmp"
cp -f "$ROOT/app/src/main/assets/loader.apk" "$F/usr/libexec/termux-x11/loader.apk"
cp "$ROOT/app/src/main/assets/scripts/host/setup_termux.sh" "$F/home/"
P=/data/data/$PKG/files/usr H=/data/data/$PKG/files/home L=/data/app/nexus/lib/arm64
cat > "$F/home/run.sh" <<EOR
echo "--- setup_termux.sh"
$L/libbash.so $H/setup_termux.sh; rc=\$?
echo "--- exit \$rc"
echo "--- proot-distro"
$P/bin/python $P/bin/proot-distro --help 2>&1 | head -4
exit \$rc
EOR
sudo chown -R 1000:1000 "$W"
sudo chmod 755 "$W"
docker run --rm --user 1000:1000 --security-opt seccomp=unconfined \
  -v "$F:/data/data/$PKG/files" -v "$N:$L" \
  -e PATH="$L:$P/bin:/system/bin" -e LD_LIBRARY_PATH="$P/lib:$P/opt/virglrenderer-android/lib" \
  -e LD_PRELOAD="$P/lib/libtermux-exec.so" -e PREFIX=$P -e HOME=$H -e TMPDIR=$P/tmp \
  -e PROOT_TMP_DIR=/data/data/$PKG/files/proot-tmp -e PD_PROOT_BIN=$L/libproot.so \
  -e PROOT_LOADER=$L/libloader.so -e PROOT_LOADER_32=$L/libloader32.so \
  -e PD_PULSEAUDIO_BIN=$L/libpulseaudio.so -e PD_PACTL_BIN=$L/libpactl.so \
  -e TERMUX_APP__PACKAGE_NAME=$PKG -e TERMUX_VERSION=flux-host -e TERMUX__PREFIX=$P -e TERMUX__HOME=$H \
  -e PULSE_RUNTIME_PATH=$H/.pulse -e FLUX_SETUP_FORCE=1 -e TERM=xterm-256color \
  -w "$P/bin" --entrypoint "$L/libbash.so" termux/termux-docker:aarch64 "$H/run.sh"
