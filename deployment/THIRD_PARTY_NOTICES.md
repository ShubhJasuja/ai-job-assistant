`browser-seccomp.json` is pinned to the browser project's v1.64.0 container profile:
https://github.com/microsoft/playwright/blob/v1.64.0/utils/docker/seccomp_profile.json

Upstream project copyright: Microsoft Corporation. Distributed under Apache License 2.0; see `BROWSER_PROFILE_LICENSE.txt`. The profile's default action denies unlisted calls and includes user-namespace operations needed by Chromium sandboxing. Review upstream changes explicitly when upgrading the browser dependency.

Local change: permit the `chroot` syscall without a container capability filter, so Chromium can create its filesystem sandbox inside its own unprivileged user namespace while the container still drops all outer capabilities. Kernel capability checks remain in force; this does not grant `CAP_SYS_CHROOT` to the non-root container process. The preflight checks that an outer-process chroot is denied.

`resume-seccomp.json` derives from the same licensed profile and additionally permits mount, unmount and pivot-root operations required inside Bubblewrap's unprivileged user/mount namespace, plus `openat2` for its patched path resolution. The PDF container still drops all outer capabilities and uses no-new-privileges. Its preflight separately checks outer chroot denial, read-only runtime, compiler capability removal, private filesystem/environment/network, timeout cleanup and output-link rejection. The browser profile itself is unchanged by the PDF derivative.
