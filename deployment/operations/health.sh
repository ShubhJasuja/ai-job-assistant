#!/bin/bash
set -euo pipefail
root="${BACKUP_DIR:-/backups}"
read -r backup < "$root/last-backup-at"
read -r ledger < "$root/last-ledger-at"
now=$(date -u +%s)
(( now-backup < 93600 && now-ledger < 180 ))
