#!/system/bin/sh
# Invoked by inotifyd on registry-directory events:
#   inotifyd PROG FILE:MASK   ->   PROG EVENTS FILE [DIRFILE]
# $1 = event codes, $2 = watched dir, $3 = changed file inside the dir.
# CloneRegistry.write() atomically replaces clones.properties via a temp file
# + rename, generating n/m/y events. Only react to that file, never to
# hook.status or the lock file, to avoid needless launcher restarts.
[ "$3" = "clones.properties" ] || [ "$3" = "clones.properties.new" ] || exit 0
MODDIR=${0%/*}
LOG=/data/local/tmp/miapp-sync.log
# Debounce the burst of events from one atomic write into a single refresh.
exec 9> "$MODDIR/sync-refresh.lock"
/system/bin/flock -n 9 9>&9 || exit 0
# Let the rename settle so sync-names reads a consistent registry.
sleep 0.4
"$MODDIR/bin/miapp" sync-names > "$LOG" 2>&1
# The desktop caches icon titles in its render layer; a TSV rewrite alone does
# not refresh them. Restart the launcher so renamed clones show immediately.
# MIUI persists the home layout in its database, so force-stop keeps icons, and
# Android automatically relaunches the HOME app after it is stopped.
# NOTE: do not redirect `am` output into the module dir (system_file label) --
# that SELinux denial breaks the binder transaction. /data/local/tmp is safe.
/system/bin/am force-stop com.miui.home >/dev/null 2>&1
echo "refreshed $(date +%H:%M:%S)" >> "$LOG"
