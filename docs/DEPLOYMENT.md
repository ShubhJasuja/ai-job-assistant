# Deploy Pathwise on Vercel and Oracle Cloud

Use a private staging environment first. The public browser origin serves the SPA and its same-origin `/api/v1/` route. The API route forwards to a separate OCI TLS hostname. Caddy requires the Vercel ingress credential and a single client address. PostgreSQL, Redis, and the PDF worker are private. Public API responses use `no-store`, and refresh cookies stay scoped to the website.

## 1. Provision staging and prepare its configuration

- Use a separate Vercel project, OCI Linux host and database for staging. Point a stable website hostname at Vercel and a separate API hostname at OCI. Use the same supported CPU architecture, kernel and container security settings for staging and the intended production release.
- Configure OCI network rules for inbound TCP 80/443. Restrict SSH to operator access. Allow outbound HTTPS to the authorized job feeds, Vercel-related TLS infrastructure and OCI Object Storage. Allow SMTP submission only after enabling mail.
- Install Docker Engine with Compose v2, Java 21, Node 24, Maven, and PowerShell 7 for the fixture scripts. Use the tested release SHA. Keep the private environment files outside the checkout with mode 0600.

| Setting | OCI | Vercel build |
| --- | --- | --- |
| `APP_DOMAIN` | API hostname, for example `api.staging.pathwise.example`, with no scheme | |
| `ACME_EMAIL` | Certificate contact | |
| `PATHWISE_PUBLIC_ORIGIN` | Exact website HTTPS origin, without a trailing slash | Same website origin |
| `PUBLIC_APP_ORIGIN`, `CORS_ALLOWED_ORIGINS` | Set both to the exact website origin | |
| `PATHWISE_OCI_API_ORIGIN` | | HTTPS origin of `APP_DOMAIN`, without a trailing slash |
| `PATHWISE_OCI_INGRESS_KEY` | Independent random base64url credential shared with the Vercel project | Same credential, as a sensitive build variable |
| `DB_USER`, `DB_NAME`, `DB_PASSWORD` | Dedicated database and credential | |
| `JWT_SECRET` | Independent random key of at least 48 bytes | |
| `VITE_API_BASE_URL` | | Leave unset for same-origin API routing |
| `VITE_PATHWISE_EXTENSION_ID` | | Optional owner-controlled Chrome Web Store extension ID |

Generate the ingress key with `openssl rand -base64 48 | tr '+/' '-_' | tr -d '=\n'` in a private terminal. Keep it out of browser variables, build logs, shared archives and source control. The generated `.vercel/output/config.json` contains the routing credential. Only `.vercel/output/static` is the public content directory.

## 2. Prepare OCI storage and run the services

Create a dedicated mode-0700 backup directory owned by UID/GID 10001. Configure `BACKUP_STORAGE_PATH`, `BACKUP_AGE_RECIPIENT`, `BACKUP_SIGNING_KEY_PATH`, and `MONITOR_WEBHOOK_URL`. Keep the decryption identity offline. Complete off-host copy and recovery setup before opening signup. See [Deployment and recovery operations](../deployment/OPERATIONS.md).

From the repository root on the OCI host, run the following with the private staging configuration.

```bash
stack=(docker compose --env-file /etc/pathwise/staging.env
  -f docker-compose.prod.yml -f deployment/compose.tls.yml
  -f deployment/compose.oci.yml -f deployment/compose.operations.yml)
"${stack[@]}" config --quiet
"${stack[@]}" up -d --build
"${stack[@]}" ps
curl -fsS http://127.0.0.1:8080/actuator/health/readiness
```

For LaTeX export, generate a separate `RESUME_PDF_WORKER_SECRET`, build `pathwise-resume-tex:local` from `latex-compiler/`, and run `mvn --batch-mode package -DskipTests`. Append `-f docker-compose.resume-worker.yml` to the Compose files. Run the PDF worker fixture on this host before using the overlay. Keep the in-process `RESUME_PDF_ENABLED` disabled in production. See [PDF worker setup](../deployment/RESUME_PDF_WORKER.md).

Use `docker compose ... stop` or `up -d` for maintenance. Preserve both named data volumes. Before a release, take and verify a fresh off-host backup. Use forward-only Flyway migrations and restore to a new empty database if a data recovery is required. Check schema compatibility before reverting application code.

## 3. Build and upload the Vercel frontend

Use a dedicated CLI-managed staging project with its dashboard Root Directory at the default. Start from a full repository checkout because the local build consumes `scripts/` and `extension/`. The CLI runs inside `frontend`, where the versioned Build Output API artifact is generated.

```bash
cd frontend
npm ci
# Load the private build variables and VERCEL_STAGING_PROJECT first.
npm run build:vercel
vercel link --yes --project "$VERCEL_STAGING_PROJECT"
vercel deploy --prebuilt
```

Attach the configured staging website domain. Run the smoke checks through that domain so the cookie, trusted origin, extension package and account email origin all agree. After approval and a green release gate, link the separate production project, rebuild with production variables, and use `vercel deploy --prebuilt --prod`. Check the target project before uploading because the first upload to a new project creates its production deployment. [Vercel Build Output API](https://vercel.com/docs/build-output-api/configuration) · [Vercel project linking](https://vercel.com/docs/cli/link) · [Vercel prebuilt deployments](https://vercel.com/docs/cli/deploy#prebuilt)

For a Git-connected Vercel build, set the dashboard Root Directory to `frontend` and enable inclusion of source files outside it. Verify that path independently in staging before using automatic deployment. [Vercel monorepo settings](https://vercel.com/docs/monorepos/monorepo-faq)

## 4. Verify the hosted path before accepting private data

1. From a network outside OCI, request `https://<website>/api/v1/auth/capabilities` and `https://<website>/api/v1/jobs/search?limit=1`. Both should return JSON. Request `https://<oci-api>/api/v1/auth/capabilities` without the ingress credential and confirm 404. Confirm `/actuator/health` is private on the OCI API hostname.
2. Register a synthetic account. Sign in, reload twice, open a private page, sign out and confirm the protected request is rejected. Repeat revoke-all and inspect the refresh cookie for `Secure`, `HttpOnly`, `SameSite=Strict`, path `/api/v1/auth`, and absence of a `Domain` attribute. Confirm private responses and cookies never produce a CDN cache hit.
3. From two controlled networks, verify rate limits attribute the true client addresses. Try a caller-supplied forwarded address and ingress header through Vercel and confirm they cannot change client attribution or origin authentication. Check untrusted browser origin denial, oversized uploads and exact forwarding of query strings.
4. Run a fresh allowed source sync, validate freshness and salary provenance, and exercise search, save, application tracking and interview practice. Use an isolated employer form and record an application only after explicit user confirmation.
5. Upload a synthetic original PDF and confirm unchanged bytes on download. Tailor and export a supported original LaTeX fixture, confirm the text, fonts and page count, and test the worker outage/recovery message. Use additional representative templates on the same OCI architecture.
6. Verify named-volume restarts, actual OCI backup upload and retrieval, ledger freshness, an isolated recovery drill, and out-of-band outage alerts. Keep public access closed until recovery evidence and operational ownership are in place.

## 5. Verify optional integrations before enabling them

- **Resume AI.** Keep `RESUME_AI_ENABLED=false` until approved. Set server-only `GROQ_API_KEY`, `RESUME_AI_MODEL`, `RESUME_AI_CALLS_PER_MINUTE`, and `RESUME_AI_CALLS_PER_DAY`. The budgets count every outbound completion, including evidence checks and repair passes. Run a small approved synthetic evaluation against the actual provider, check quota and data terms, and review grounding, errors and latency. Keep the general `AI_ENABLED` flag off.
- **Account email.** Verify your sending domain and provider access, then configure `ACCOUNT_MAIL_ENABLED`, `ACCOUNT_SIGN_IN_EMAIL_ENABLED`, `ACCOUNT_MAIL_FROM`, `MAIL_ENCRYPTION_KEY`, and the `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD` settings. Start with the mail switch off. An operator with an owned staging inbox should verify registration, resend, reset, sign-in alerts and subscribed notification delivery. See [Account lifecycle setup](../ACCOUNT_LIFECYCLE.md).
- **Browser extension.** Build the release ZIP with the exact website origin. For store distribution, submit through the owner’s Chrome Web Store publisher account, configure the resulting signed item ID and rebuild the web app. Exercise pairing, consent, profile links, disconnect and user-confirmed tracking in Chrome and Edge on supported test forms. Resume upload and final submission stay manual. See [Extension distribution](../extension/README.md).

Keep this release on staging until the deployment and production-remediation gates are complete.
