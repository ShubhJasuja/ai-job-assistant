# Compiler image advisory review — 2026-10-30

## Web runtime follow-up — 2026-11-02

Trivy 0.76.1 with the refreshed November 2 database reported zero OS-package matches for the final `pathwise-backend:release-finish` image (`target/backend-os-final.json`) and the patched `pathwise-frontend:release-finish` image (`target/frontend-os-patched-final.json`). The first frontend scan found 49 matches, including a critical Brotli decoder issue and high curl issues, with vendor fixes available. The stable Alpine upgrade now installs Brotli 1.2.1-r0 and curl/libcurl 8.23.0-r0 before application assets are copied. The final rescan found zero matches. These results cover the scanned OS package inventories, not Java/npm dependencies, the host kernel or penetration testing. The compiler worker assessment below remains the October 30 scan of its unchanged image; it is not a fresh zero-finding result.

## Compiler worker

The local Trivy 0.76.1 OS-package scan of `pathwise-resume-worker:local` reports **zero critical and 75 high package/advisory matches**, representing **18 distinct CVEs**, without fixed versions reported for the installed Debian 13 packages. Package repetition explains the difference between match and CVE counts. The complete JSON report is an ignored verification artifact, `target/worker-os-current.json`; it records the scanned image identity. This is not a clean-image or penetration-test certification.

The previous Debian 12 runtime included an affected Bubblewrap version and critical package matches. Debian 13 supplies the [patched Bubblewrap 0.12.0](https://security-tracker.debian.org/tracker/CVE-2026-87766); the worker build enforces that minimum. The actual sandbox and original/tailored compilation passed after the upgrade. No privileged fallback or Docker socket is used.

## Reachability assessment

The assessments below are engineering inferences from the affected functions, the fixed native compiler command, and the verified container/namespace contract. They do not remove findings from the scan or assert that native libraries are generally safe. Reassess when adding formats, archives, executable templates, external resources, GUI support or a different worker/host.

| Findings | Required surface | Current Pathwise contract and assessment |
|---|---|---|
| CVE-2022-4055 | `xdg-mail` hands crafted mailto data to Thunderbird | The worker never opens links or starts a desktop mail client. PDF links are document content; outside viewers remain outside this server assessment. |
| [CVE-2025-69720](https://security-tracker.debian.org/tracker/CVE-2025-69720) | `infocmp` parses attacker-controlled terminal capabilities | Neither the worker nor its fixed compiler command invokes `infocmp`. Compiler I/O uses pipes and noninteractive mode. |
| CVE-2026-12064, CVE-2026-8458 | curl's SFTP/SCP default-protocol or Negotiate connection reuse | curl is used only for a fixed unauthenticated loopback HTTP health URL. Resume transport uses Java's HTTP client. The compiler has a separate network namespace. |
| [CVE-2026-15308](https://security-tracker.debian.org/tracker/CVE-2026-15308), CVE-2026-7210 | Python HTML/XML parsing | The service and PDF validation run in Java. The compile command is fixed to pdflatex/xelatex with shell escape disabled; it does not start Python parsers. |
| CVE-2026-19445, CVE-2026-19553 | Python SSL context switching or improperly configured `wrap_bio` | No Python server or Python TLS transport is used. |
| CVE-2026-82049, [CVE-2026-9538](https://security-tracker.debian.org/tracker/CVE-2026-9538) | Python/Perl archive extraction | The worker accepts three bounded text fields and single-file LaTeX only. It does not unpack candidate archives or invoke these archive APIs. |
| CVE-2026-16742 | A logged-in systemd-homed account and home-record modification | There is no homed daemon, operating-system login workflow or mounted home-account service. The worker is a fixed non-root UID. |
| CVE-2026-54369 | A privileged caller performs pathname-based ACL updates | No privileged ACL caller is provided. All outer capabilities are dropped; the filesystem is read-only except bounded temporary storage. |
| [CVE-2026-76642](https://security-tracker.debian.org/tracker/CVE-2026-76642), CVE-2026-78408, CVE-2026-78409, CVE-2026-78410 | Privileged mount hooks, root cgroup authority, or an authorized fstab mount | No privileged mount/nsenter helper or fstab workflow accepts candidate input. Bubblewrap uses fixed namespace paths; new privileges and outer capabilities remain unavailable. Its own path-resolution fix is enforced separately. |
| [CVE-2026-88806](https://security-tracker.debian.org/tracker/CVE-2026-88806), CVE-2026-88807 | Replies from a malicious X server | The compiler is headless, its environment is cleared, and it receives no host display socket or network access. There is no X server workflow. |

The verified preflight checks outer chroot denial, private filesystem/environment, read-only runtime, zero child capabilities, parent-network denial, process timeout cleanup and output symlink rejection. Resource limits still matter if a native parser crashes or exhausts memory. Only bounded validated output reaches the web service; saved approval/revision is checked again before returning it.

## Release handling

Retain the findings and re-scan the final host/image before exposure. Do not mix Debian unstable packages into the supported runtime solely to make a report green. Do not disable isolation or grant privileges to get a template working. Vendor updates, the target kernel/seccomp behavior, framework maintenance choice, and operating ownership belong to the public release review. Public deployment is explicitly owner-deferred. The current inference is limited to this single-file, headless, isolated service; it is not an automatic exception for other application or browser-worker images.
