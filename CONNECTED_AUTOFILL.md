# Connected browser autofill

Profile supplies reviewed reusable application identity and a confirmed default original resume. Settings → Browser autofill provides the extension download and last 20 private activity entries. In Chrome/Edge, open a supported employer application, invoke the extension, connect the signed-in Pathwise tab once and review/fill each form. No application record, preparation wizard or routine JSON transfer is needed.

## Trust and lifetime

The extension creates a 192-bit one-use nonce, valid for five minutes. An explicit user confirmation in the authenticated portal connects a Chrome runtime port to the stable unpacked extension ID. The extension checks the exact sender origin and consumes the nonce before accepting messages. Session state and candidate bytes exist in memory only. Both ends expire after 30 minutes; closing, disconnecting or changing accounts clears the connection. The portal accepts only package/check/report operations, never arbitrary authenticated requests. Access credentials and cookies never cross the port.

Chrome's [external connection allowlist](https://developer.chrome.com/docs/extensions/reference/manifest/externally-connectable), [port messaging](https://developer.chrome.com/docs/extensions/develop/concepts/messaging) and [manifest public key](https://developer.chrome.com/docs/extensions/reference/manifest/key) provide the transport and stable development identity. The key does not attest a store publication. Publisher signing/distribution is an owner action. Public packaging requires an exact HTTPS `PATHWISE_PUBLIC_ORIGIN`; local builds accept loopback origins only. The extension still has only activeTab/scripting permissions and no network client, cookie access or persisted candidate storage.

## Saved data and approval

Authenticated package creation checks owner, identity revision, current default resume revision/content confirmation and destination. It renders the actual saved PDF outside the database transaction, then checks the snapshot again before returning bytes. A change during rendering fails with a recoverable conflict. Schema 2 contains the selected values/PDF, hashes, expiry and export ID, without credentials or a fictitious draft ID. Original LaTeX uses the configured isolated compiler; unavailable compilation fails instead of substituting another layout.

Before every connected fill the portal revalidates the owner, current snapshot, exact destination and expiry. Per-form inspection and explicit single-use fill consent remain required. Unknown/legal/sensitive answers stay manual. Existing values, changed forms, wrong/closed destinations and unsupported controls remain protected. The extension never submits, clicks Next or updates Applied. Employer scripts may receive fields/uploads as soon as filling occurs, as stated in consent.

V39 stores minimal private audit metadata: owner, revisions, destination host/path and hashes, timestamps, and optional browser-reported filled/manual counts. No candidate bytes, meaningful query string or account credential is stored in this table. Reports are single-use and explicitly browser-reported, not verified employer receipts. Metadata expires after 30 days; private export includes it and account deletion cascades it without affecting another owner. Do not modify applied V39.

The optional existing saved-preparation package fallback retains its separate exact-snapshot/approval contract. It is disclosed as an optional fallback rather than the normal workflow. Unsupported hosts, embedded cross-origin forms, authentication/MFA/CAPTCHA and final submission remain manual.
