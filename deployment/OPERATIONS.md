# Deployment and recovery operations

## Supported layout

The production Compose stack runs PostgreSQL 15, Redis 7, Java 21 and a static React frontend. The TLS overlay adds Caddy with a pinned image digest, persistent certificate storage and automatic public certificates after DNS is configured. Backend and frontend host ports remain loopback-only. Expose only the edge's 80/443 ports; keep PostgreSQL, Redis, the backend and the application/PDF workers private. The [Vercel and OCI deployment guide](../docs/DEPLOYMENT.md) covers the split-host ingress.

Nginx trusts forwarded client addresses only from private proxy networks, and the production servlet container uses native proxy forwarding. This is valid only for the documented private/loopback topology. An independently exposed Nginx/backend listener requires a different explicit trust configuration. The edge replaces untrusted forwarded client headers. Auth IP limits must represent the client, not group all candidates behind the proxy's address.

The edge supplies a same-origin Content Security Policy, HSTS and browser security headers. Resume PDF blob frames and application styles are permitted; remote scripts are not. Production logs use Spring Boot's structured Logstash JSON format. Private actuator diagnostics remain ADMIN-only; public liveness/readiness return minimal status. Readiness includes database and Redis connectivity; source-feed outages do not prevent browsing an existing catalog.

## Owner prerequisites

No public host, domain, SMTP sender, backup destination or notification endpoint has been configured. The required owner steps, after inspecting the tested artifacts, are:

1. Provide an always-on Linux Docker host and a hostname whose A/AAAA records point to it. Reserve capacity for the bounded runtime services and separate workers; do not infer capacity from a developer laptop or run build/load benchmarks concurrently with runtime verification.
2. Configure private deployment environment values for database, Redis, a random signing secret, exact trusted HTTPS origins and the hostname/certificate contact. Generate secrets in the host secret manager; never print resolved Compose configuration.
3. Verify an SMTP sender and set the variables in ACCOUNT_LIFECYCLE.md. Account mail and all external notification delivery stay off until configured.
4. Configure a private, off-host-synchronized backup directory, encryption recipient and signing key. Keep the age decryption identity offline, separate from the host. Store the trusted verification key independently of backup storage.
5. Configure an HTTPS operational webhook or external uptime monitor and test its failure/recovery delivery. A healthy Docker badge is not proof someone receives alerts.

Validate without displaying secrets:

```sh
docker compose --env-file /etc/pathwise/production.env -f docker-compose.prod.yml -f deployment/compose.tls.yml -f deployment/compose.operations.yml config --quiet
docker compose --env-file /etc/pathwise/production.env -f docker-compose.prod.yml -f deployment/compose.tls.yml -f deployment/compose.operations.yml up -d --build
```

Use a private staging hostname first. A public certificate needs real DNS, external reachability and persistent edge storage; the local test CA does not establish those conditions. The API image builds from clean sources with a Maven dependency cache. Frontend image builds use supported Node 24 LTS; production serves static assets and does not run Node.

## Encrypted backups

The operations image uses PostgreSQL's custom dump format, age encryption and Ed25519 metadata signatures. The signed, encrypted metadata binds the ciphertext hash and creation timestamp. No plaintext database backup is written to the backup directory. The backup worker holds the public encryption recipient and private signing key, not the age decryption identity.

Generate keys outside the repository using `age-keygen` and `openssl genpkey -algorithm ED25519`. Export the signing public key using `openssl pkey -pubout`. Do not paste private key material into messages. Backups and key filenames are excluded from Git/build contexts as an additional precaution.

The worker runs as UID/GID 10001 with a read-only root filesystem, no added capabilities and bounded memory/processes. Provision the dedicated backup directory for UID 10001 (mode 0700) and its read-only signing-key file for that user (mode 0400). Only those dedicated paths should be changed; do not recursively change unrelated host directories.

- Database archive: once every 24 hours; local generated snapshots expire after 14 days.
- Independent deletion ledger: every minute; each ledger includes the current 30-day deletion receipt window. Local ledger archives expire after two days.
- Backup health fails after 26 hours without a database archive or three minutes without a ledger archive.
- Off-host synchronization must preserve these retention bounds and complete with a monitored, explicit recovery point objective. An unconfigured remote copy is not a backup of a failed host. The local implementation does not promise zero-loss replication.

### OCI off-host copy

Create a private Object Storage bucket outside the application host's failure boundary. Use an OCI instance principal with object creation and inspection scoped to the backup bucket. Give recovery operators a separate principal for object reads. Configure remote lifecycle rules for the snapshot and deletion-ledger prefixes. Review retention with the account-deletion policy and keep stale archives out of the recovery workflow.

On OCI, install the OCI CLI and `flock`. Use a dedicated `pathwise-backup` account that can read the UID 10001 backup directory and write its own systemd state directory. Install the repository under `/opt/pathwise`, or adjust the unit's `ExecStart` to the actual path. Set `BACKUP_STORAGE_PATH`, `OCI_BACKUP_NAMESPACE`, `OCI_BACKUP_BUCKET`, and optionally `OCI_BACKUP_PREFIX` in `/etc/pathwise/backup-sync.env`. Keep access to that file restricted.

```bash
sudo install -m 0644 deployment/operations/pathwise-backup-sync@.service /etc/systemd/system/
sudo install -m 0644 deployment/operations/pathwise-backup-sync@.timer /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now pathwise-backup-sync@snapshot.timer pathwise-backup-sync@ledger.timer
sudo systemctl list-timers 'pathwise-backup-sync@*'
```

The two units work independently so a large snapshot cannot delay the deletion ledger. Each transfer sends the expected age ciphertext and signed metadata, uploading the signature last. Progress advances after the complete object set succeeds. Monitor the latest complete signed object remotely, along with each service's failure state. Run a real restore drill from downloaded objects to verify the IAM policy, completeness and recovery time. [OCI instance-principal CLI](https://docs.oracle.com/en-us/iaas/Content/API/SDKDocs/cliusing.htm) · [Object permissions](https://docs.oracle.com/en-us/iaas/Content/Identity/policyreference/objectstoragepolicyreference.htm)

## Restoration

Restore only into an empty, isolated database with public traffic and every execution/ingestion worker stopped. `restore.sh` refuses a populated target, requires the explicit `RESTORE_INTO_EMPTY_DATABASE` acknowledgement, and requires plaintext scratch storage on a dedicated tmpfs mount. It verifies metadata signatures, authenticated decryption, ciphertext hashes, a backup age of at most 14 days and a current independent deletion ledger (at most five minutes old and no older than the snapshot).

Mount encrypted archives and trusted keys read-only. Set `PGHOST`, `PGUSER`, `PGDATABASE`, `PGPASSWORD`, `AGE_IDENTITY_FILE`, `BACKUP_VERIFY_KEY_FILE`, `SNAPSHOT_DIR`, `LEDGER_DIR`, `RESTORE_ACK`, and a sufficiently sized `RESTORE_WORK_DIR` tmpfs. Never point the procedure at a populated/live database.

The dump and deletion reconciliation commit together. Reconciliation removes deleted accounts and retains those deletion receipts for subsequent backups. All old sessions/recovery links and unconsumed approvals are invalidated. Queued execution is cancelled, and running submissions become uncertain. Corresponding preparation audit events are recorded. Shared jobs and surviving candidate content remain.

The five-minute ledger rule also applies after host loss. A periodic off-host archive by itself cannot produce a fresh ledger after the authoritative database and its writer are both lost. Before public signup, prove that an independent, current deletion ledger can be regenerated from surviving PostgreSQL or point-in-time recovery infrastructure. Keep private traffic closed if this evidence is unavailable.

Keep traffic closed if reconciliation or any smoke check fails. Apply current forward-only migrations, confirm ownership/privacy and saved/export flows, verify current external provider allowances (especially any lifetime quota), then restart the permitted workers. Never restore an older quota ledger and assume an external provider's allowance reset. Do not roll database migrations backwards to roll back application code.

## Monitoring

The private monitor checks readiness, backup freshness, repeated or stale source failures and, when account mail is enabled, overdue or recently failed mail. It sends minimal state-change JSON to an explicitly configured HTTPS webhook. Initial healthy state stays quiet, unchanged states are suppressed, recovery is reported, and failed delivery retries with the same event ID. The mail check reports an aggregate count. Configure an independent uptime service to detect loss of the whole host.

## Local verification tools

- `scripts/Test-ProductionContainers.ps1`: fresh production migrations and authorization, Nginx cookie rotation and replay checks, restart persistence and a real browser through an isolated local HTTPS edge. Add `-BrowserSuite` for the full Playwright suite against that stack. The test CA is accepted in the fixture clients.
- `scripts/Test-OciIngress.ps1`: isolated Caddy test for forwarding, cookies, cache control and rejection of unauthorized direct traffic.
- `scripts/test-oci-backup-sync.sh`: checks the transfer contract, retry behavior and artifact allowlist with a synthetic OCI CLI.
- `scripts/Test-BackupRestore.ps1`: encrypted/signed backup, actual restore, post-snapshot deletion reconciliation, shared/private preservation, stale execution invalidation, non-empty refusal and tamper refusal.
- `scripts/Test-Monitor.ps1`: owned HTTP endpoint verifies quiet initial state, failures, recovery, source degradation, duplicate suppression and retry identity.
- `scripts/Test-ResumePdfWorker.ps1`: actual original/tailored compilation and authenticated private transport, replay rejection and mandatory namespace/filesystem/network/timeout preflight. The optional production-container PDF fixture additionally checks the HTTPS studio and stopped-worker recovery.
- `frontend/checks/read-capacity.mjs` (run from `frontend`): 96 bounded searches/suggestions/private reads at concurrency eight, using an owned synthetic account removed afterward. It accepts only the local API ports and saves counts/latency, never response bodies or credentials. The production fixture runs it on its disposable catalog; run it separately on the development catalog for meaningful inventory-size observations.

The production-container fixture also stops its own Redis container, verifies readiness becomes unavailable, confirms writes fail closed while bounded public reads remain usable, and verifies readiness recovery after restart. It never stops the development Redis container.

All tools use disposable, uniquely named resources; existing development volumes are never mounted. Current results and limitations are recorded in PROJECT_REVIEW.md. These tests do not replace real DNS/CA deployment, off-host storage, operational ownership or representative production load testing.

References: [Caddy HTTPS](https://caddyserver.com/docs/automatic-https), [PostgreSQL pg_dump](https://www.postgresql.org/docs/15/app-pgdump.html), [age](https://github.com/FiloSottile/age), [Spring structured logging](https://docs.spring.io/spring-boot/3.5/reference/features/logging.html), [Node release support](https://nodejs.org/en/about/previous-releases).
