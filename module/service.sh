#!/system/bin/sh
MODDIR=${0%/*}
exec 9> "$MODDIR/service.lock"
/system/bin/flock -n 9 9>&9 || exit 0
. "$MODDIR/status-description.sh"
until [ "$(/system/bin/getprop sys.boot_completed)" = 1 ]; do sleep 2; done
"$MODDIR/bin/miapp" status > "$MODDIR/status.log" 2>&1
"$MODDIR/bin/miapp" boot-spaces > "$MODDIR/boot-spaces.log" 2>&1
# Custom clone names: inotifyd watches the registry directory and runs
# sync-refresh.sh on each clones.properties replacement, which rebuilds the
# launcher TSV (miapp-custom-names.tsv) and restarts the launcher so renames
# take effect at once. The 15s loop below also polls the registry stamp as a
# fallback in case inotifyd died or an event was missed; sync-refresh.sh
# dedupes by stamp, so the launcher only restarts on an actual change.
# Watch the same registry directory Java uses (Registry.DIR: legacy installs
# keep miapp_instances, otherwise miapp_xspace).
DATA_DIR=/data/system/miapp_xspace
[ -d /data/system/miapp_instances ] && DATA_DIR=/data/system/miapp_instances
mkdir -p "$DATA_DIR"
# Content stamp of the registry. Keep in sync with sync-refresh.sh.
clones_stamp() {
  stat -c '%i:%s:%Y' "$1/clones.properties" 2>/dev/null
  cksum < "$1/clones.properties" 2>/dev/null
}
# Catch up on renames made while the service was down: if the registry
# changed since the last recorded sync, run the full refresh (with launcher
# restart); otherwise just rebuild the TSV quietly without disturbing the
# desktop on every boot.
last_clones=$(clones_stamp "$DATA_DIR")
recorded_clones=$(cat "$MODDIR/.sync-names.stamp" 2>/dev/null)
if [ -n "$last_clones" ] && [ "$last_clones" != "$recorded_clones" ]; then
  "$MODDIR/sync-refresh.sh" poll "$DATA_DIR" clones.properties
else
  "$MODDIR/bin/miapp" sync-names > /data/local/tmp/miapp-sync.log 2>&1
  printf '%s\n' "$last_clones" > "$MODDIR/.sync-names.stamp"
fi
last_clones=$(clones_stamp "$DATA_DIR")
/system/bin/pkill -f 'inotifyd.*sync-refresh\.sh' 2>/dev/null
/system/bin/inotifyd "$MODDIR/sync-refresh.sh" "$DATA_DIR:nmy" > /data/local/tmp/miapp-inotifyd.log 2>&1 &
# Regenerate only after package/locale changes. The owner-label map is published
# atomically and survives boots; native Runtime reloads it on the next DTO encode.
last_labels=
last_state=
while [ -d "$MODDIR" ] && [ ! -f "$MODDIR/disable" ] && [ ! -f "$MODDIR/remove" ]; do
  if ! /system/bin/timeout -k 2 12 "$MODDIR/bin/miapp" health "$MODDIR" > "$MODDIR/health.log" 2>&1; then
    miapp_description "状态检查失败或超时：查看 health.log"
  fi
  current_labels="$(stat -c '%Y:%i:%s' /data/system/packages.xml 2>/dev/null):$(getprop persist.sys.locale)"
  if [ "$current_labels" != "$last_labels" ]; then
    if "$MODDIR/bin/miapp" refresh-titles > "$MODDIR/titles.log" 2>&1; then
      last_labels="$current_labels"
    fi
  fi
  # Per-user package state changes even when the shared APK is still installed.
  current_state=$(stat -c '%n:%Y:%i:%s' /data/system/users/userlist.xml /data/system/users/*.xml /data/system/users/*/package-restrictions.xml /data/system/packages.xml 2>/dev/null)
  if [ "$current_state" != "$last_state" ]; then
    if "$MODDIR/bin/miapp" repair-launcher > "$MODDIR/launcher-repair.log" 2>&1; then
      last_state="$current_state"
    fi
  fi
  # Polling fallback for clone renames (inotifyd is the fast path). Only an
  # actual clones.properties change triggers sync-names + launcher restart;
  # sync-refresh.sh re-checks the stamp under its lock, so a change inotifyd
  # already handled does not restart the desktop a second time. On failure
  # keep last_clones stale so the next pass retries.
  current_clones=$(clones_stamp "$DATA_DIR")
  if [ "$current_clones" != "$last_clones" ]; then
    if "$MODDIR/sync-refresh.sh" poll "$DATA_DIR" clones.properties; then
      last_clones=$(clones_stamp "$DATA_DIR")
    fi
  fi
  sleep 15
done
if [ -d "$MODDIR" ]; then miapp_description "已禁用/待卸载：重启后生效"; fi
