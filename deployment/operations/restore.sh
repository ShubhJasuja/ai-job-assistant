#!/bin/bash
set -euo pipefail
umask 077
: "${RESTORE_ACK:?Set RESTORE_ACK=RESTORE_INTO_EMPTY_DATABASE}" "${AGE_IDENTITY_FILE:?}" "${SNAPSHOT_DIR:?}" "${LEDGER_DIR:?}" "${BACKUP_VERIFY_KEY_FILE:?}" "${PGHOST:?}" "${PGUSER:?}" "${PGDATABASE:?}" "${PGPASSWORD:?}"
[[ "$RESTORE_ACK" == RESTORE_INTO_EMPTY_DATABASE ]] || exit 1
[[ $(psql -XAt -v ON_ERROR_STOP=1 -c "SELECT count(*) FROM pg_tables WHERE schemaname='public'") == 0 ]] || { echo 'Refusing to overwrite a populated database.' >&2; exit 1; }
work="${RESTORE_WORK_DIR:-/restore}"
mkdir -p "$work"
[[ $(stat -f -c %T "$work") == tmpfs ]] || { echo 'Restore plaintext must use a dedicated tmpfs mount.' >&2; exit 1; }
scratch=$(mktemp -d "$work/private-XXXXXXXX")
trap '[[ "$scratch" == "$work"/private-* ]] && rm -rf -- "$scratch"' EXIT
openssl pkeyutl -verify -rawin -pubin -inkey "$BACKUP_VERIFY_KEY_FILE" -in "$SNAPSHOT_DIR/metadata.json.age" -sigfile "$SNAPSHOT_DIR/metadata.sig" > /dev/null
openssl pkeyutl -verify -rawin -pubin -inkey "$BACKUP_VERIFY_KEY_FILE" -in "$LEDGER_DIR/metadata.json.age" -sigfile "$LEDGER_DIR/metadata.sig" > /dev/null
age -d -i "$AGE_IDENTITY_FILE" -o "$scratch/metadata.json" "$SNAPSHOT_DIR/metadata.json.age"
age -d -i "$AGE_IDENTITY_FILE" -o "$scratch/ledger-metadata.json" "$LEDGER_DIR/metadata.json.age"
[[ $(sha256sum "$SNAPSHOT_DIR/database.dump.age" | cut -d' ' -f1) == $(jq -er .ciphertextSha256 "$scratch/metadata.json") ]] || { echo 'Backup integrity check failed.' >&2; exit 1; }
[[ $(sha256sum "$LEDGER_DIR/deletions.csv.age" | cut -d' ' -f1) == $(jq -er .ciphertextSha256 "$scratch/ledger-metadata.json") ]] || { echo 'Ledger integrity check failed.' >&2; exit 1; }
snapshot_epoch=$(date -u -d "$(jq -er .createdAt "$scratch/metadata.json")" +%s)
ledger_epoch=$(date -u -d "$(jq -er .createdAt "$scratch/ledger-metadata.json")" +%s)
now=$(date -u +%s)
(( now-snapshot_epoch <= 1209600 && snapshot_epoch <= now && ledger_epoch >= snapshot_epoch && ledger_epoch <= now && now-ledger_epoch <= 300 )) || { echo 'Use a backup within 14 days and a current independent deletion ledger (within five minutes).' >&2; exit 1; }
# Complete AEAD verification before sending anything to PostgreSQL.
age -d -i "$AGE_IDENTITY_FILE" -o "$scratch/database.dump" "$SNAPSHOT_DIR/database.dump.age"
age -d -i "$AGE_IDENTITY_FILE" -o "$scratch/deletions.csv" "$LEDGER_DIR/deletions.csv.age"
pg_restore --list "$scratch/database.dump" > /dev/null
# One transaction covers the dump and privacy reconciliation. A producer error
# prevents the final COMMIT from reaching PostgreSQL.
{
  printf 'BEGIN;\n'
  pg_restore --no-owner --no-privileges --file=- "$scratch/database.dump"
  printf '\nSET LOCAL search_path TO public, pg_temp;\nCREATE TEMP TABLE restored_deletions(former_user_id BIGINT NOT NULL,deleted_at TIMESTAMPTZ NOT NULL);\nCOPY restored_deletions FROM STDIN WITH CSV HEADER;\n'
  cat "$scratch/deletions.csv"
  printf '\\.\n'
  cat /opt/pathwise-operations/reconcile-deletions.sql
} | psql -X -v ON_ERROR_STOP=1
echo 'Restore and deletion reconciliation completed. Keep traffic closed until application smoke checks pass.'
