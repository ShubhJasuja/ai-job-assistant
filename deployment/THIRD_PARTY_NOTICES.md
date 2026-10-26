`browser-seccomp.json` is pinned to the browser project's v1.64.0 container profile:
https://github.com/microsoft/playwright/blob/v1.64.0/utils/docker/seccomp_profile.json

Upstream project copyright: Microsoft Corporation. Distributed under Apache License 2.0; see `BROWSER_PROFILE_LICENSE.txt`. The profile's default action denies unlisted calls and includes user-namespace operations needed by Chromium sandboxing. Review upstream changes explicitly when upgrading the browser dependency.
