#!/bin/bash
set -euo pipefail
umask 077
: "${AGE_RECIPIENT:?}" "${BACKUP_SIGNING_KEY_FILE:?}"
root="${BACKUP_DIR:-/backups}"
[[ "$root" == /* && "$root" != / ]] || exit 1
mkdir -p "$root"
root=$(cd "$root" && pwd -P)
[[ "$root" != / ]] || exit 1
stamp=$(date -u +%Y%m%dT%H%M%SZ)
pending=$(mktemp -d "$root/.ledger-pending-XXXXXXXX")
trap '[[ "$pending" == "$root"/.ledger-pending-* ]] && rm -rf -- "$pending"' EXIT
psql -X -v ON_ERROR_STOP=1 -c 'COPY (SELECT former_user_id,deleted_at FROM account_deletion_receipts ORDER BY deleted_at) TO STDOUT WITH CSV HEADER' | age -r "$AGE_RECIPIENT" -o "$pending/deletions.csv.age"
digest=$(sha256sum "$pending/deletions.csv.age" | cut -d' ' -f1)
jq -n --arg createdAt "$(date -u +%FT%TZ)" --arg sha256 "$digest" '{format:1,createdAt:$createdAt,ciphertextSha256:$sha256}' | age -r "$AGE_RECIPIENT" -o "$pending/metadata.json.age"
openssl pkeyutl -sign -rawin -inkey "$BACKUP_SIGNING_KEY_FILE" -in "$pending/metadata.json.age" -out "$pending/metadata.sig"
mv -- "$pending" "$root/ledger-$stamp"
date -u +%s > "$root/last-ledger-at.tmp"
mv "$root/last-ledger-at.tmp" "$root/last-ledger-at"
while IFS= read -r -d '' expired; do
  [[ "$expired" =~ /ledger-[0-9]{8}T[0-9]{6}Z$ ]] && rm -rf -- "$expired"
done < <(find "$root" -mindepth 1 -maxdepth 1 -type d -name 'ledger-*' -mtime +1 -print0)
