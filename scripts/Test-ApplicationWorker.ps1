param([string]$Image = 'pathwise-application-worker:local')
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$profile = Join-Path $root 'deployment/browser-seccomp.json'
# No database credentials, host mounts, published ports or external navigation.
$runtimeArgs=@('--rm','--init','--user','10001:10001','--read-only','--memory','1536m','--cpus','1.5','--pids-limit','256','--shm-size','256m','--cap-drop','ALL','--security-opt','no-new-privileges:true','--security-opt',"seccomp=$profile",'--tmpfs','/tmp:rw,nosuid,nodev,noexec,size=512m,mode=1777','--env','PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1')
$denial=& docker run @runtimeArgs --entrypoint /usr/sbin/chroot $Image / /bin/true 2>&1
if($LASTEXITCODE -eq 0 -or "$denial" -notmatch 'Operation not permitted|Permission denied'){throw 'Outer-process chroot isolation was not verified.'}
Write-Output 'Outer-process chroot correctly denied with all capabilities dropped.'
& docker run @runtimeArgs $Image --application-browser-self-check
if ($LASTEXITCODE -ne 0) { throw 'The sandboxed browser self-check failed. Keep employer automation disabled; do not disable the sandbox or use privileged mode.' }
Write-Output 'Sandboxed application browser self-check passed without external navigation.'
