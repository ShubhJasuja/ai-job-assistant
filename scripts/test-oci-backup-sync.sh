#!/bin/bash
set -euo pipefail
sync="${1:-$(dirname "$0")/../deployment/operations/sync-oci.sh}"
fixture=$(mktemp -d)
trap '[[ -n "$fixture" && "$fixture" == "${TMPDIR:-/tmp}"/tmp.* ]] && rm -rf -- "$fixture"' EXIT
export BACKUP_STORAGE_PATH="$fixture/backups" OCI_BACKUP_SYNC_STATE="$fixture/state"
export OCI_BACKUP_NAMESPACE=fixture_namespace OCI_BACKUP_BUCKET=fixture_bucket
export UPLOADS="$fixture/uploads" FAIL_ONCE="$fixture/fail"
export PATH="$fixture/bin:$PATH"
mkdir -p "$fixture/bin" "$BACKUP_STORAGE_PATH" "$UPLOADS"
cat > "$fixture/bin/oci" <<'EOF'
#!/bin/bash
set -euo pipefail
[[ "$1 $2 $3 $4 $5" == '--auth instance_principal os object put' ]]
shift 5
while (($#)); do
  case "$1" in
    --namespace-name|--bucket-name) shift 2 ;;
    --name) name=$2; shift 2 ;;
    --file) file=$2; shift 2 ;;
    --no-overwrite) immutable=true; shift ;;
    --no-multipart|--verify-checksum) shift ;;
    *) exit 3 ;;
  esac
done
[[ "${immutable:-false}" == true ]]
if [[ -e "$FAIL_ONCE" && "$name" == */metadata.json.age ]]; then
  rm -- "$FAIL_ONCE"
  exit 4
fi
dest="$UPLOADS/$name"
mkdir -p "$(dirname "$dest")"
if [[ ! -e "$dest" ]]; then cp -- "$file" "$dest"; fi
printf '%s\n' "$name" >> "$UPLOADS/requests"
EOF
chmod 700 "$fixture/bin/oci"
snapshot=snapshot-20261112T010000Z
ledger=ledger-20261112T010100Z
for item in "$snapshot" "$ledger"; do
  folder="$BACKUP_STORAGE_PATH/$item"
  mkdir "$folder"
  printf 'age-encryption.org/v1\nfixture\n' > "$folder/metadata.json.age"
  printf 'fixture-signature\n' > "$folder/metadata.sig"
  printf 'private-key-fixture\n' > "$folder/key.pem"
done
cp "$BACKUP_STORAGE_PATH/$snapshot/metadata.json.age" "$BACKUP_STORAGE_PATH/$snapshot/database.dump.age"
cp "$BACKUP_STORAGE_PATH/$ledger/metadata.json.age" "$BACKUP_STORAGE_PATH/$ledger/deletions.csv.age"
bash "$sync" snapshot
[[ -s "$UPLOADS/pathwise/$snapshot/metadata.sig" && ! -e "$UPLOADS/pathwise/$snapshot/key.pem" ]]
touch "$FAIL_ONCE"
if bash "$sync" ledger; then exit 1; fi
[[ ! -e "$UPLOADS/pathwise/$ledger/metadata.sig" ]]
bash "$sync" ledger
[[ -s "$UPLOADS/pathwise/$ledger/metadata.sig" ]]
count=$(wc -l < "$UPLOADS/requests")
bash "$sync" snapshot
bash "$sync" ledger
[[ "$(wc -l < "$UPLOADS/requests")" == "$count" ]]
invalid=ledger-20261112T010200Z
mkdir "$BACKUP_STORAGE_PATH/$invalid"
printf 'plaintext' > "$BACKUP_STORAGE_PATH/$invalid/deletions.csv.age"
if bash "$sync" ledger; then exit 1; fi
[[ "$(wc -l < "$UPLOADS/requests")" == "$count" ]]
echo 'OCI backup transfer fixture passed: ciphertext-only, immutable, resumable, and signature uploaded last.'
