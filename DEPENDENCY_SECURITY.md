# Dependency review

Runtime dependency checks use the resolved Maven graph, not just direct declarations. `scripts/Audit-RuntimeDependencies.ps1` submits public package names/versions to the [OSV batch API](https://google.github.io/osv.dev/api/#tag/vulnerability/operation/OSV_QueryAffectedBatch), retains every advisory match and fails on unreviewed matches or an incomplete response. It sends no repository source, credentials or candidate content. `scripts/Audit-FrontendDependencies.ps1` runs npm audit, resolves the reported advisory chains against exact lockfile locations, retains the full report and fails on any unreviewed underlying advisory, incomplete response or expired exact-version review. CI runs both. Passing with explicitly reviewed findings is not a clean audit.

The October 30 maintenance updates Jackson, Netty, Commons Lang, HttpComponents, Log4j API, embedded Tomcat and PostgreSQL JDBC within the existing runtime families. Exact versions live in `pom.xml`. The first resolved scan found 26 matches; after these updates, two Spring MVC matches remain visible with exact-version, time-limited non-applicability reviews:

- [CVE-2026-47890](https://spring.io/security/cve-2026-47890/): requires view fragments streamed using SSE and attacker-controlled content reaching another user. Pathwise's response-body APIs do not stream view fragments.
- [CVE-2026-47884](https://spring.io/security/cve-2026-47884/): requires XSLT view rendering and an implicit wildcard view mapping. Pathwise has neither an XSLT view/resolver nor implicit application view handlers.

`FrameworkExposureTest` verifies these application conditions. `dependency-advisory-review.json` lists the exact package/version, evidence and review deadline. Changes to those workflows require renewed assessment. These are retained advisory matches, not a zero-CVE claim. Public 6.2.x fixes for these advisories are not available from the current framework line; the framework maintenance/support choice must be reviewed before public release and by the recorded deadline. Do not substitute an untested framework major upgrade or paid repository credentials silently.

To repeat:

```powershell
./scripts/Audit-FrontendDependencies.ps1
mvn org.apache.maven.plugins:maven-dependency-plugin:3.8.1:list -DincludeScope=runtime -DoutputFile=target/runtime-dependencies.txt
./scripts/Audit-RuntimeDependencies.ps1
trivy image --image-src docker --pkg-types os --scanners vuln --disable-telemetry --format json --output target/worker-os.json pathwise-resume-worker:local
```

OS image packages require a separate image scan against the final image digest. Dependency checks do not replace container/kernel patching, a threat review or penetration testing. A scanner/network failure is an unavailable result, never a clean scan. Current measured results and remaining deployment gates are in PROJECT_REVIEW.md and RELEASE_EXECUTION.md.

The TeX/worker runtime moved from Debian 12 to Debian 13 after the OS scan identified the old Bubblewrap path-resolution advisory. The build now requires at least 0.12.0. The recorded updated worker OS scan has no critical matches and 75 high package/advisory matches without vendor fixes. Multiple packages repeat the same advisory. These findings are **not** waived by the two Maven reviews above. The current [server reachability review](CONTAINER_SECURITY_REVIEW.md) records all 18 distinct CVEs and the relevant service restrictions; retain the complete report and re-check the actual host/kernel and vendor updates before public exposure. No image scan uploads or publisher accounts are needed with the local open-source scanner.

## November 2 frontend follow-up

The fresh npm database reported a high [cross-realm redirect-header advisory](https://github.com/advisories/GHSA-mrwp-f3q8-3g9p); the lockfile now resolves the patched `follow-redirects` 1.16.2. The earlier zero-finding npm result was time-specific and is superseded.

The remaining [minimatch pattern-amplification advisory](https://github.com/advisories/GHSA-g3hv-75wg-m249) is reported against 3.1.5 and 10.2.6, producing 16 moderate direct/transitive package entries for one underlying advisory. The advisory describes attacker-controlled patterns with optimization level at least two. Version 3 lacks that preprocessing API; version 10 is used by TypeScript lint tooling. Application candidate/job text is never used as build/lint patterns. React Query's legacy dependency also lists the Node-only `broadcast-channel` cleanup chain; the deployed runtime is nginx serving a browser bundle, not a Node service invoking that filesystem cleanup. These are scoped reachability inferences, not deletion of audit findings or a universal exception. Do not force minimatch 11 into version-3 callers: its exports differ. Review the tooling/legacy dependency migration and any vendor backports before public release and by 2026-11-30. Keep untrusted inputs out of CI configuration and rerun the complete audit when dependencies change.

The final frontend OS scan initially found fixable Brotli/curl advisories in the cached nginx base. `Dockerfile.frontend` now runs the stable Alpine package upgrade before copying application assets. Final image scans and runtime verification are recorded in PROJECT_REVIEW.md; Maven/npm findings remain separate from OS results.
