#!/bin/bash
set -euo pipefail
root="${BACKUP_DIR:-/backups}"
until pg_isready -q; do sleep 5; done
while true; do
  if ! /opt/pathwise-operations/ledger.sh; then echo 'Deletion ledger backup failed.' >&2; fi
  now=$(date -u +%s)
  last=0
  [[ ! -f "$root/last-backup-at" ]] || read -r last < "$root/last-backup-at"
  if (( now-last >= 86400 )); then
    if ! /opt/pathwise-operations/backup.sh; then echo 'Database backup failed.' >&2; fi
  fi
  sleep 60
done
