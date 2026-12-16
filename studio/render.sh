#!/usr/bin/env bash
# bash render.sh out.png bastion elma_strike bortnik_cast silva
set -eu
if (( $# < 1 || $# > 5 )); then echo "bash render.sh out.png [bastion elma bortnik silva]" >&2; exit 2; fi
out=$(realpath -m "$1")
shift
root=$(cd "$(dirname "$0")" && pwd)
if [ -z "${BA_ASSETS:-}" ]; then
  for d in "$root/../backpack-arena/resourcepack/assets/backpackarena" "$root"/../../../BackpackArena-1214-*/backpack-arena/resourcepack/assets/backpackarena; do
    if test -f "$d/models/item/model_bastion.json"; then export BA_ASSETS="$(realpath "$d")"; break; fi
  done
fi
case $# in
  1) size=1080x1080 ;;
  2) size=1480x1000 ;;
  3) size=1920x980 ;;
  *) size=2240x896 ;;
esac
export DISPLAY=:102 LIBGL_ALWAYS_SOFTWARE=true LP_NUM_THREADS=3 GODOT_SILENCE_ROOT_WARNING=1
# One private display per render. Serialize successive calls to avoid races.
exec 9>"$root/.render.lock"
flock 9
xvfb="${XVFB:-$root/../../virtual/usr/bin/Xvfb}"
[ -x "$xvfb" ] || xvfb=Xvfb
"$xvfb" :102 -screen 0 2560x1440x24 -nolisten tcp 9>&- &
xpid=$!
trap 'kill "$xpid" 2>/dev/null || true; wait "$xpid" 2>/dev/null || true' EXIT
for i in {1..100}; do if xdpyinfo -display :102 >/dev/null 2>&1; then break; fi; sleep .03; done
kill -0 "$xpid"
timeout 55 godot --path "$root" --audio-driver Dummy --resolution "$size" -- --render "$out" "$@"
