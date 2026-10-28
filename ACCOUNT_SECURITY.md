# Account sessions

## Implemented contract

Registration and login create a revocable device session. Access credentials expire after the configured JWT lifetime (currently 15 minutes). A seven-day, absolute-lifetime refresh credential is issued only as the `pathwise_refresh` HttpOnly cookie, restricted to `/api/v1/auth`, with `SameSite=Strict`. Production requires `Secure`; development and isolated tests allow HTTP explicitly. JSON responses never expose the refresh credential.

V33 stores SHA-256 hashes of cryptographically random opaque refresh credentials. Refresh consumes a credential once and rotates it. Reuse revokes that device session, including previously issued access credentials. Account-row locking serializes rotation, sign-out and global revocation; concurrent replay cannot create two usable grants. Twenty active device sessions are permitted; a new login revokes the oldest beyond this bound. Expired credential hashes are removed daily; expired session records are removed after another 30 days.

- `POST /api/v1/auth/refresh`: JSON request, trusted browser Origin (or same-origin Fetch Metadata), refresh cookie; returns a new access credential and replaces the cookie.
- `POST /api/v1/auth/logout`: JSON request with the same browser-origin checks; revokes the cookie session or authenticated access session and clears the cookie.
- `POST /api/v1/auth/logout-all`: authenticated JSON request; increments the owner's authentication version and revokes every device session.

Auth mutation responses cannot be cached. Explicit trusted-origin CORS permits credentials; wildcard credentialed CORS remains prohibited. Auth requests retain the existing bounded per-process limiter and deployment proxy limits. Distributed limits are still a release requirement.

Legacy access credentials without a session ID remain valid until their normal expiry unless the account's authentication version changes. Legacy JWT refresh credentials are not accepted. Existing users may need to sign in once to obtain a cookie session. Case-insensitive email uniqueness is enforced without merging accounts; migration must stop for operator review if a pre-existing case collision exists.

## Browser behavior

Use the same-origin `/api` proxy in development and hosted deployments. A separately configured API URL must be an explicitly trusted, same-site deployment compatible with Strict cookies; unrelated cross-site frontend/API domains are unsupported. Do not weaken cookie policy to accommodate a hosting layout accidentally.

The frontend coordinates refresh and authentication with a Web Lock where supported, shares one renewal across simultaneous failed requests within a tab, and binds requests/responses to the original account. Same-owner renewal does not remount editors. Temporary renewal failures retain unsaved edits and permit retry. Sign-out clears local state only after server confirmation.

Access JWTs still reside in localStorage for compatibility with existing workflows. They are short-lived and revocable, but remain exposed to same-origin script compromise. Moving access state into memory with cookie bootstrap, a broader XSS/CSP audit and stronger distributed abuse controls remain outstanding. Recovery, verification and private data controls now have verified local workflows; see ACCOUNT_LIFECYCLE.md. Public deployment and real sender activation are deferred by the owner. This does not certify public-release readiness.

## Verification

Backend coverage exercises cookie attributes, hashed storage, token-purpose separation, rotation, replay, simultaneous reuse, expiry, session limits, case-insensitive accounts, trusted origins and global revocation. A PostgreSQL integration case verifies the real migration and transaction behavior. Browser cases cover concurrent expiry, unsaved resume edits during a temporary refresh failure, retry persistence and server-confirmed sign-out. Final run results are recorded in PROJECT_REVIEW.md.
