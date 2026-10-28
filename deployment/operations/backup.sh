#!/bin/bash
set -euo pipefail
umask 077
: "${PGHOST:?}" "${PGUSER:?}" "${PGDATABASE:?}" "${PGPASSWORD:?}" "${AGE_RECIPIENT:?}" "${BACKUP_SIGNING_KEY_FILE:?}"
root="${BACKUP_DIR:-/backups}"
[[ "$root" == /* && "$root" != / ]] || { echo 'Use an absolute dedicated backup directory.' >&2; exit 1; }
mkdir -p "$root"
root=$(cd "$root" && pwd -P)
[[ "$root" != / ]] || exit 1
stamp=$(date -u +%Y%m%dT%H%M%SZ)
pending=$(mktemp -d "$root/.pending-XXXXXXXX")
trap '[[ "$pending" == "$root"/.pending-* ]] && rm -rf -- "$pending"' EXIT
pg_dump --format=custom --no-owner --no-privileges | age -r "$AGE_RECIPIENT" -o "$pending/database.dump.age"
digest=$(sha256sum "$pending/database.dump.age" | cut -d' ' -f1)
version=$(psql -XAt -v ON_ERROR_STOP=1 -c 'SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank DESC LIMIT 1')
jq -n --arg createdAt "$(date -u +%FT%TZ)" --arg sha256 "$digest" --arg schema "$version" '{format:1,createdAt:$createdAt,ciphertextSha256:$sha256,schema:$schema}' | age -r "$AGE_RECIPIENT" -o "$pending/metadata.json.age"
openssl pkeyutl -sign -rawin -inkey "$BACKUP_SIGNING_KEY_FILE" -in "$pending/metadata.json.age" -out "$pending/metadata.sig"
mv -- "$pending" "$root/snapshot-$stamp"
date -u +%s > "$root/last-backup-at.tmp"
mv "$root/last-backup-at.tmp" "$root/last-backup-at"
# Only generated snapshot directories inside the dedicated root are eligible.
while IFS= read -r -d '' expired; do
  [[ "$expired" =~ /snapshot-[0-9]{8}T[0-9]{6}Z$ ]] && rm -rf -- "$expired"
done < <(find "$root" -mindepth 1 -maxdepth 1 -type d -name 'snapshot-*' -mtime +13 -print0)
echo 'Encrypted database backup completed.'
