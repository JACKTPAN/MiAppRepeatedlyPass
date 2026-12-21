#!/system/bin/sh
# Invoked by inotifyd on registry-directory events:
#   inotifyd PROG FILE:MASK   ->   PROG EVENTS FILE [DIRFILE]
# $1 = event codes, $2 = watched dir, $3 = changed file inside the dir.
# service.sh also calls it directly (polling fallback) with the same shape:
#   sync-refresh.sh poll "$DATA_DIR" clones.properties
# CloneRegistry.write() atomically replaces clones.properties via a temp file
# + rename, generating n/m/y events. Only react to that file, never to
# hook.status or the lock file, to avoid needless launcher restarts.
[ "$3" = "clones.properties" ] || [ "$3" = "clones.properties.new" ] || exit 0
MODDIR=${0%/*}
LOG=/data/local/tmp/miapp-sync.log
# Same registry directory Java uses (legacy installs keep miapp_instances);
# inotifyd passes the watched dir as $2, polling passes DATA_DIR the same way.
DATA_DIR=$2
if [ -z "$DATA_DIR" ]; then
  DATA_DIR=/data/system/miapp_xspace
  [ -d /data/system/miapp_instances ] && DATA_DIR=/data/system/miapp_instances
fi
# Content stamp of the registry: inode/size/mtime plus a checksum, so a
# same-second same-size rewrite is still detected. Keep in sync with the
# identical helper in service.sh.
clones_stamp() {
  stat -c '%i:%s:%Y' "$1/clones.properties" 2>/dev/null
  cksum < "$1/clones.properties" 2>/dev/null
}
# Wait for the lock instead of dropping the event with flock -n: a rename
# that lands while a previous refresh runs must not be lost. Waiters then
# re-check the stamp below and exit quietly if that refresh already covered
# their change, so a burst still collapses into one launcher restart.
exec 9> "$MODDIR/sync-refresh.lock"
/system/bin/flock 9 9>&9 || exit 0
# Let the rename settle so sync-names reads a consistent registry.
sleep 0.4
stamp=$(clones_stamp "$DATA_DIR")
recorded=$(cat "$MODDIR/.sync-names.stamp" 2>/dev/null)
# Already synced this exact registry content (inotifyd + polling overlap, or
# a queued event for a change an earlier refresh picked up): nothing to do.
# An empty stamp means clones.properties is gone; always run then so stale
# custom names are cleared.
if [ -n "$stamp" ] && [ "$stamp" = "$recorded" ]; then exit 0; fi
if ! /system/bin/timeout -k 2 12 "$MODDIR/bin/miapp" sync-names > "$LOG" 2>&1; then
  echo "sync-names failed $(date +%H:%M:%S)" >> "$LOG"
  exit 1
fi
printf '%s\n' "$stamp" > "$MODDIR/.sync-names.stamp"
# The desktop caches icon titles in its render layer; a TSV rewrite alone does
# not refresh them. Restart the launcher so renamed clones show immediately.
# MIUI persists the home layout in its database, so force-stop keeps icons, and
# Android automatically relaunches the HOME app after it is stopped.
# NOTE: do not redirect `am` output into the module dir (system_file label) --
# that SELinux denial breaks the binder transaction. /data/local/tmp is safe.
/system/bin/am force-stop com.miui.home >/dev/null 2>&1
echo "refreshed $(date +%H:%M:%S)" >> "$LOG"
