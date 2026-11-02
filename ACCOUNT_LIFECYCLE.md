# Account recovery and private data

## Email setup

Email is disabled by default. Configure a verified sender with any SMTP provider that supports authenticated STARTTLS. Public deployment requires the owner's hosting account, domain and sender verification; none has been purchased or configured by this change.

Set these in the host's secret manager, never in frontend variables or Git:

| Setting | Value |
|---|---|
| `ACCOUNT_MAIL_ENABLED` | `true` after all settings below are ready |
| `ACCOUNT_MAIL_FROM` | The verified sender address |
| `PUBLIC_APP_ORIGIN` | The exact public HTTPS origin, without a trailing slash or path |
| `MAIL_ENCRYPTION_KEY` | An independently generated 32-byte random key encoded in base64 |
| `SMTP_HOST`, `SMTP_PORT` | Provider SMTP endpoint; port 587 by default |
| `SMTP_USER`, `SMTP_PASSWORD` | SMTP credentials from the provider |
| `SMTP_STARTTLS` | `true`; production rejects disabling it |

Use the same origin in trusted CORS configuration. SMTP connections, reads and writes each have a five-second timeout. Development alone permits an HTTP loopback public origin and a local non-TLS mailbox. No real recipient was used during automated verification.

## Recovery and verification

Forgot-password requests return the same response for existing and unknown addresses. Each existing account has a database-serialized one-minute cooldown and five-request bound per rolling 24 hours for each purpose, in addition to API/proxy rate limits. Link credentials are random, hashed at rest, expire after 30 minutes for password reset or 24 hours for email verification, and work once. A newer requested link invalidates its predecessor and cancels its still-pending encrypted message. Opening a link does not consume it: verification requires a button and password reset requires a submitted form. Tokens use the URL fragment and are removed from the visible URL after the form captures them.

Reset and authenticated password changes lock the account, validate password bounds and revoke all sessions atomically. Changing a password requires the current password. Verification proves possession of the email link; it does not create a login session. Settings shows the actual verification status and allows requesting a verification email. Unconfigured email is shown explicitly rather than pretending a message was sent.

## Mail queue and retention

Messages are transactionally persisted with their account action. Their bodies, including the links, are encrypted with AES-256-GCM and per-message associated data. Credentials and provider exception text are not logged. Workers lock one due row per transaction, send with bounded SMTP timeouts, retry with exponential backoff and stop after five attempts. SMTP acceptance is not proof of recipient delivery. A process failure after SMTP acceptance but before transaction commit can cause a repeated email; the contained action remains single-use.

Successful, expired or permanently failed messages lose their encrypted body. Daily cleanup expires overdue pending messages even if delivery is disabled, removes expired action hashes after one additional day, and removes completed email metadata after 30 days. Keep the encryption key stable while messages are pending; rotating it without draining the queue makes those messages unreadable. Plan key rotation and resend links as needed.

## Data controls

Authenticated account export streams a ZIP containing NDJSON entries for the stored profile, profile sections, originals and versions, archived workspace documents, applications and audit events, preferences, legacy letters/practice, session metadata and email history. Password hashes, refresh/action credentials and encrypted mail bodies are excluded. Imported document text/LaTeX is exported as stored; original binary upload bytes and generated exports that were not retained cannot be reconstructed by an archive.

The Settings download encrypts the ZIP in the browser using AES-256-GCM with a PBKDF2-SHA-256-derived key (600,000 iterations), a random 128-bit salt and random 96-bit nonce. The passphrase never reaches the API or local storage. The `.pathwise.enc` file contains a versioned header and authenticated ciphertext; Settings can decrypt it locally and download the ZIP. Use a passphrase of at least 12 characters and retain it separately: it cannot be recovered. The browser workflow is limited to 100 MB per archive to bound memory use. The temporary server-to-browser transfer is still protected by HTTPS; client encryption protects the saved download, not a compromised browser or device. Treat both the encrypted archive and any decrypted ZIP as private and do not commit or share them unintentionally.

Deletion requires the exact phrase `DELETE MY ACCOUNT` and current password. The account lock and execution-draft locks protect the operation. Running/queued application actions and uncertain submissions block deletion until resolved; the deletion does not cancel a real submission or erase an unresolved audit. All owner-scoped live content, archived documents and credentials are removed in one transaction. Shared job listings and other users remain. A failure rolls back deletion.

Backups are separate from live data. A minimal deletion receipt contains only the former internal account ID, a random receipt ID and timestamp, retained for 30 days for restoration reconciliation; it contains no contact details or candidate content. Production must export this ledger independently and define/enforce backup expiry before public signup. A deleted account can remain in access-controlled backups until that configured retention ends. Restoring a backup requires reapplying deletion requests recorded after that backup before permitting traffic. Operator procedures and evidence belong in the release operations documentation, not an unsupported instant-erasure promise.
