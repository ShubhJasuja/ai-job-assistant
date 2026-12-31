# Isolated original-template PDF export

The optional PDF service compiles a saved single-file LaTeX original and its reviewed version. Structured resumes continue using the existing network-free PDF/DOCX renderer. Public deployment is not enabled by this document.

## Trust and resource boundary

The web service sends only the saved original source, saved tailored source and intended text. Ownership, approval and revision checks run before and after compilation. A changed or unapproved version returns 409 instead of stale bytes. The worker starts without Spring, database clients or account credentials. It has no Docker socket, host mounts, public ports or outbound network in the supplied overlay.

Each native compiler runs in a separate bubblewrap user/mount/PID/network/IPC/UTS namespace, with cleared environment, dropped capabilities, a read-only public TeX runtime and a private bounded temporary directory. Shell escape is disabled. The startup self-check must pass; unsupported kernels or seccomp policies fail closed. Do not use privileged mode, mount the Docker daemon or disable the sandbox to resolve startup errors.

The TeX runtime uses Debian 13. The worker build requires Bubblewrap 0.12.0 or newer for its fixed path resolution; older packages fail the build. The PDF-only seccomp derivative permits `openat2` for that resolution and returns ENOSYS for denied `clone3`, retaining the existing argument-filtered `clone` fallback used by glibc. This does not grant outer capabilities. Known OS-package advisories remain visible in the release review; isolation is not a zero-CVE certification.

Requests and responses use independent HMAC authentication, body digests, timestamps and one-use nonces. Configure a separate random secret of at least 48 bytes, with at least 16 distinct characters. Do not reuse JWT, database or provider credentials. Rotate the web service and worker together; in-flight requests may need retry. An HTTP address is allowed only for the named private Compose service or loopback. Other endpoints require HTTPS and must remain access restricted.

Source fields are limited to 200,000 characters each; HTTP bodies to 3 MB, compiler logs to 2 MB and PDFs to 8 MB. Two render requests run at once, with bounded HTTP threads/queue. Each TeX pass has a 20-second limit. The container limits CPU, memory, processes and temporary storage. Original/tailored page count, dimensions, extractable bullet order and passive PDF actions are validated. No fonts or margins are silently changed to make text fit.

The service is stateless: it does not queue exports durably. A stopped/crashed worker produces a recoverable error, preserving the saved source and approval. Retry the same revision after recovery. Files exist only on bounded container tmpfs and are removed after each request; container restart discards leftovers. Never log request bodies or signing keys.

## Build and local verification

Build the existing `latex-compiler` image as `pathwise-resume-tex:local`, run the backend verification/package, then:

```powershell
docker build --build-context application_artifact=./target -f Dockerfile.resume-worker -t pathwise-resume-worker:local .
./scripts/Test-ResumePdfWorker.ps1
./scripts/Test-ProductionContainers.ps1 -BackendImage pathwise-backend:verified -FrontendImage pathwise-frontend:verified -PdfWorkerImage pathwise-resume-worker:local
```

The first fixture uses an owned internal Docker network and a separate Node probe; only synthetic PDF artifacts leave it. The second uses disposable PostgreSQL/Redis and an owned local HTTPS browser. Neither publishes the application nor touches existing database volumes. CI runs both.

## Optional hosting artifact

Add `docker-compose.resume-worker.yml` to the existing production Compose command only when hosting is authorized. Set `RESUME_PDF_WORKER_SECRET` privately. The overlay connects the API and renderer on an internal network, sets `RESUME_PDF_ENABLED=false`, and waits for worker health. The `prod` startup guard rejects the local Docker compiler. `/health` confirms startup/isolation readiness; a synthetic authenticated render is the separate deployment smoke gate.

Only supported single-file templates with installed packages/fonts are accepted. Scanned PDFs, external files and arbitrary template bundles are not reconstructed. Real public host/kernel compatibility and operating ownership remain deployment gates.

If the startup fixture reports a sandbox launch failure, inspect the host's kernel and Docker security logs for a user-namespace, seccomp or AppArmor denial. Run the same image and startup fixture on the release architecture with the intended policy. The self-check separately identifies filesystem exposure, inherited secrets, capabilities, runtime write access and a network probe that failed to execute. Keep the renderer disabled on a host that fails preflight.
