param([string]$Image='pathwise-resume-worker:local')
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$suffix=[Guid]::NewGuid().ToString('N').Substring(0,8)
$name="pathwise-pdf-test-$suffix"
$network="pathwise-pdf-test-net-$suffix"
$profile=(Resolve-Path -LiteralPath (Join-Path $root 'deployment/resume-seccomp.json')).Path
$priorSecret=$env:RESUME_PDF_WORKER_SECRET
try {
    $env:RESUME_PDF_WORKER_SECRET=[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(64))
    docker network create --internal $network | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Could not create the owned PDF test network.'}
    docker run -d --name $name --network $network --network-alias pdf-worker --read-only --cap-drop ALL --security-opt no-new-privileges --security-opt "seccomp=$profile" --memory 768m --memory-swap 768m --cpus 1 --pids-limit 128 --tmpfs /tmp:rw,nosuid,nodev,noexec,size=128m,mode=1777 -e RESUME_PDF_WORKER_SECRET $Image | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Could not start the isolated PDF worker.'}
    $ready=$false
    for($attempt=0;$attempt -lt 30;$attempt++){if((docker inspect --format '{{.State.Status}}' $name) -eq 'exited'){break};docker exec $name curl --fail --silent --max-time 2 http://127.0.0.1:8091/health *> $null;if($LASTEXITCODE -eq 0){$ready=$true;break};Start-Sleep -Seconds 2}
    if(!$ready){docker logs --tail 20 $name;throw 'The PDF sandbox/worker did not become ready.'}
    $fixture=(Resolve-Path (Join-Path $root 'frontend/checks/resume-worker.mjs')).Path
    $artifacts=Join-Path $root 'target/hosted-pdf-tests'
    New-Item -ItemType Directory -Force $artifacts | Out-Null
    docker run --rm --network $network --read-only --cap-drop ALL --security-opt no-new-privileges --memory 128m -e RESUME_PDF_WORKER_SECRET -e PDF_WORKER_TEST_ORIGIN=http://pdf-worker:8091 -e PDF_WORKER_TEST_OUTPUT=/artifacts -v "${fixture}:/checks/check.mjs:ro" -v "${artifacts}:/artifacts:rw" node:24-alpine node /checks/check.mjs
    if($LASTEXITCODE -ne 0){throw 'Owned PDF rendering/authentication checks failed.'}
    $configuration=docker inspect $name | ConvertFrom-Json
    if(!$configuration.HostConfig.ReadonlyRootfs -or $configuration.HostConfig.Privileged -or $configuration.Config.User -ne '10001:10001'){throw 'PDF worker lost its read-only non-root isolation.'}
    if(@($configuration.Mounts|Where-Object Type -eq 'bind').Count -ne 0){throw 'The PDF worker unexpectedly mounted host files.'}
    if(@($configuration.Config.Env|Where-Object {$_ -match '^(DB_PASSWORD|JWT_SECRET|GROQ_API_KEY)='}).Count -ne 0){throw 'Application credentials entered the PDF worker.'}
    Write-Output 'PDF worker isolation and actual compilation passed. No database, employer or public deployment was used.'
} finally {
    docker rm -f $name 2>$null | Out-Null
    docker network rm $network 2>$null | Out-Null
    Remove-Item Env:PDF_WORKER_TEST_ORIGIN -ErrorAction SilentlyContinue
    if($null -eq $priorSecret){Remove-Item Env:RESUME_PDF_WORKER_SECRET -ErrorAction SilentlyContinue}else{$env:RESUME_PDF_WORKER_SECRET=$priorSecret}
}
