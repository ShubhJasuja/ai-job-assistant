# Isolated application execution

Ordinary production API processes enqueue work and do not launch browsers. The optional overlay runs a dedicated non-web execution role against the existing database. It imports only execution services/repositories, exposes no HTTP/debug port, and launches one bounded child process at a time. Each child receives only its approved task through stdin; credentials and candidate documents are never command arguments or shared browser profiles.

Before enabling, obtain destination-specific employer authorization and define `application-assistance.targets` in a private YAML file outside the repository. Set `APPLICATION_TARGETS_FILE` to that file. Each target needs its existing exact origin/path, source identity, mode and authorization reference. Do not add general job-board hosts or guess permission from public job-feed access. No example enables a real employer.

Build and run the explicit overlay:

```sh
mvn --batch-mode clean verify -Dspring.profiles.active=test
docker compose -f docker-compose.prod.yml -f docker-compose.application-worker.yml --profile application-automation build
docker compose -f docker-compose.prod.yml -f docker-compose.application-worker.yml --profile application-automation up -d
```

The image consumes the already verified JAR through a separate BuildKit artifact context; it copies no other build outputs. A standalone build is `docker build --build-context application_artifact=./target -f Dockerfile.application-worker -t pathwise-application-worker:local .`. Check sandbox/runtime availability without any external navigation using the worker image with `--application-browser-self-check` and the same non-root/seccomp/resource settings. Do not treat a successful image build as proof that the host permits Chromium's sandbox.

Run `pwsh -File scripts/Test-ApplicationWorker.ps1` after that standalone build. It uses the container security/resource settings without credentials, mounts or published ports and navigates only to `about:blank`. A nonzero exit is a deployment blocker on that host. This check does not certify an employer workflow or outbound network policy.

The local 2026-10-27 image attempt could not install browser dependencies because the official Ubuntu repositories refused outbound connections (HTTP and HTTPS). The sandbox self-check therefore did not run locally. See AUTOMATION_IMPLEMENTATION.md and the delivery CI for current evidence; do not infer Linux runtime readiness from the Windows fixture tests.

The image installs the Chromium version matching the Java dependency, uses a non-root user and enables Chromium sandboxing. The compose overlay bounds memory, CPU, PIDs, shared memory and temporary storage, drops capabilities, uses a read-only filesystem and denies privilege escalation. It mounts no Docker socket or host home directory. The pinned seccomp profile follows the upstream browser project's container guidance, allowing user namespaces needed by the sandbox. Hosts must actually permit unprivileged user namespaces; a failed sandbox must remain a failure, not be bypassed with privileged mode or disabled sandboxing.

The pinned Java SDK driver is copied into `/opt/application-driver` during image construction and executed from that read-only location. Temporary storage remains `noexec`; the runtime must not extract and execute a driver from `/tmp`. Cache/config files use bounded temporary directories. The preinstalled-driver environment is forwarded to browser children, without forwarding database or provider credentials. This corrects the earlier CI preflight's executable permission failure without relaxing its sandbox or temporary filesystem policy.

Use a dedicated database credential with only the execution tables and required owned document/job/application access. Keep the target configuration readable only by the deployment operator/container user. Configure egress policy at the deployment boundary; application code additionally validates exact destinations and public DNS addresses at connection time. Do not add host networking or broad proxy exceptions. All service clocks should use UTC.

Queue claims are durable and unique. A queued task can be cancelled; an executing submission cannot be cancelled safely. Expired fill jobs fail safely. Interrupted claimed submissions become uncertain and are never automatically repeated. Browser processes expire within the bounded worker deadline; final HTTP submission requests have no automatic retries. Review private operation events and queue failures for recovery. Confirm uncertain outcomes externally; never reset them to queued as a recovery shortcut.

Application snapshots/field reports are private persisted user data; operation records contain IDs, hashes and states rather than duplicate documents. Do not retain screenshots/cookies in production. Fixture screenshots in ignored test output contain synthetic data only. Backup, user deletion and retention policies must be applied to the existing private application store. Runtime and sandbox compatibility must be verified on the actual deployment host before enabling employer traffic; local fixture tests are not partner certification or a public-release certificate.

Users can discard inactive private preparations through the reviewed deletion action. It removes the snapshot, form report and associated preparation/task events while preserving original resumes and tracker entries. Active, confirmed and uncertain records cannot be discarded through this action. Set a documented retention period and backup erasure process before public release; this feature does not imply automatic deletion from retained backups.
