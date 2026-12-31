#!/bin/bash
set -euo pipefail
umask 077
: "${BACKUP_STORAGE_PATH:?}" "${OCI_BACKUP_NAMESPACE:?}" "${OCI_BACKUP_BUCKET:?}" "${OCI_BACKUP_SYNC_STATE:?}"
case "${1:-}" in
  snapshot) payload=database.dump.age ;;
  ledger) payload=deletions.csv.age ;;
  *) echo 'Choose snapshot or ledger.' >&2; exit 2 ;;
esac
kind="$1"
prefix="${OCI_BACKUP_PREFIX:-pathwise}"
[[ "$prefix" =~ ^[a-zA-Z0-9_-]+$ ]] || exit 2
[[ "$BACKUP_STORAGE_PATH" == /* && "$OCI_BACKUP_SYNC_STATE" == /* ]] || exit 2
root=$(cd "$BACKUP_STORAGE_PATH" && pwd -P)
[[ "$root" != / ]] || exit 2
mkdir -p "$OCI_BACKUP_SYNC_STATE"
destination=$(printf '%s\n' "$OCI_BACKUP_NAMESPACE" "$OCI_BACKUP_BUCKET" "$prefix" | sha256sum | cut -d' ' -f1)
state="$OCI_BACKUP_SYNC_STATE/$destination-$kind"
exec 9>"$state.lock"
flock -n 9
last=''
if [[ -f "$state" ]]; then read -r last < "$state"; fi
shopt -s nullglob
for dir in "$root"/"$kind"-*; do
  name="${dir##*/}"
  [[ "$name" =~ ^$kind-[0-9]{8}T[0-9]{6}Z$ && -d "$dir" && ! -L "$dir" ]] || continue
  [[ "$name" > "$last" ]] || continue
  for file in "$payload" metadata.json.age metadata.sig; do
    [[ -f "$dir/$file" && ! -L "$dir/$file" && -s "$dir/$file" ]] || exit 1
    if [[ "$file" == *.age ]]; then
      [[ "$(head -c 21 "$dir/$file")" == 'age-encryption.org/v1' ]] || exit 1
    fi
  done
  # The signature is the completion marker. Never transfer keys or plaintext files.
  for file in "$payload" metadata.json.age metadata.sig; do
    oci --auth instance_principal os object put --namespace-name "$OCI_BACKUP_NAMESPACE" \
      --bucket-name "$OCI_BACKUP_BUCKET" --name "$prefix/$name/$file" --file "$dir/$file" \
      --no-overwrite --no-multipart --verify-checksum >/dev/null
  done
  printf '%s\n' "$name" > "$state.tmp"
  mv -- "$state.tmp" "$state"
  echo "Off-host $kind synchronized: $name"
done
