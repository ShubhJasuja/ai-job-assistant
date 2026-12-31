param(
    [string]$BackendImage='pathwise-backend:audit',
    [string]$FrontendImage='pathwise-frontend:audit',
    [string]$PdfWorkerImage='',
    [ValidateRange(30,300)][int]$StartupTimeoutSeconds=180,
    [switch]$BrowserSuite,
    [switch]$BrowserOnly,
    [string]$TestPattern=''
)
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$suffix=[Guid]::NewGuid().ToString('N').Substring(0,8)
$network="pathwise-audit-$suffix"
$db="pathwise-audit-db-$suffix"
$redis="pathwise-audit-redis-$suffix"
$dbVolume="pathwise-audit-db-data-$suffix"
$redisVolume="pathwise-audit-redis-data-$suffix"
$backend="pathwise-audit-api-$suffix"
$frontend="pathwise-audit-web-$suffix"
$edge="pathwise-audit-edge-$suffix"
$pdfWorker="pathwise-audit-pdf-$suffix"
$pdfNetwork="pathwise-audit-pdf-net-$suffix"
$priorPdfSecret=$env:RESUME_PDF_WORKER_SECRET
$env:POSTGRES_PASSWORD=[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(48))
$env:DB_PASSWORD=$env:POSTGRES_PASSWORD
$env:JWT_SECRET=[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(64))
$created=@()
$fixtureCaddy=$null
function Invoke-BrowserSuite([string]$AdminToken){
    $settings=@{
        PLAYWRIGHT_BASE_URL='https://localhost:18443'
        E2E_API_BASE_URL='https://localhost:18443'
        E2E_ADMIN_TOKEN=$AdminToken
        E2E_LIVE_AI='false'
        RUN_LIVE_RESUME_AI='false'
    }
    $previous=@{}
    foreach($key in $settings.Keys){$previous[$key]=[Environment]::GetEnvironmentVariable($key);[Environment]::SetEnvironmentVariable($key,$settings[$key])}
    Push-Location (Join-Path $root 'frontend')
    try{
        $arguments=@('run','test:e2e','--','--workers=1')
        if($TestPattern){$arguments+=@('--grep',$TestPattern)}
        & npm @arguments
        if($LASTEXITCODE -ne 0){throw 'Isolated Playwright checks failed.'}
    }finally{
        Pop-Location
        foreach($key in $previous.Keys){[Environment]::SetEnvironmentVariable($key,$previous[$key])}
    }
}
function Invoke-CatalogBurst {
    $client=[Net.Http.HttpClient]::new()
    try {
        $requests=@(1..24 | ForEach-Object { $client.GetAsync('http://127.0.0.1:18088/api/v1/jobs/search?limit=1') })
        $success=0
        foreach($request in $requests) {
            $response=$request.GetAwaiter().GetResult()
            try { if([int]$response.StatusCode -eq 200){ $success++ } }
            finally { $response.Dispose() }
        }
        if($success -lt 16){throw "Catalog burst did not exercise the proxy budget ($success successful reads)."}
    } finally { $client.Dispose() }
}
try {
    docker network create $network | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot create isolated test network.'}
    $pdfArgs=@()
    if($PdfWorkerImage){
        $env:RESUME_PDF_WORKER_SECRET=[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(64))
        docker network create --internal $pdfNetwork | Out-Null
        if($LASTEXITCODE -ne 0){throw 'Cannot create private PDF test network.'}
        $pdfProfile=(Resolve-Path (Join-Path $PSScriptRoot '../deployment/resume-seccomp.json')).Path
        docker run -d --name $pdfWorker --network $pdfNetwork --network-alias resume-pdf-worker --read-only --cap-drop ALL --security-opt no-new-privileges --security-opt "seccomp=$pdfProfile" --memory 768m --memory-swap 768m --cpus 1 --pids-limit 128 --tmpfs /tmp:rw,nosuid,nodev,noexec,size=128m,mode=1777 -e RESUME_PDF_WORKER_SECRET $PdfWorkerImage | Out-Null
        if($LASTEXITCODE -ne 0){throw 'Cannot start the private PDF worker.'};$created+=$pdfWorker
        $pdfArgs=@('-e','RESUME_PDF_WORKER_URL=http://resume-pdf-worker:8091','-e','RESUME_PDF_WORKER_SECRET')
    }
    docker run -d --name $db --network $network --network-alias db -v "${dbVolume}:/var/lib/postgresql/data" -e POSTGRES_USER=audit -e POSTGRES_DB=audit -e POSTGRES_PASSWORD postgres:15-alpine | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot start isolated database.'};$created+=$db
    docker run -d --name $redis --network $network --network-alias redis -v "${redisVolume}:/data" redis:7-alpine redis-server --appendonly yes --maxmemory 96mb --maxmemory-policy noeviction | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot start isolated Redis.'};$created+=$redis
    $ready=$false
    for($i=0;$i -lt 20;$i++){docker exec $db psql -XAt -U audit -d audit -c 'SELECT 1' *> $null;if($LASTEXITCODE -eq 0){$ready=$true;break};Start-Sleep -Seconds 2}
    if(!$ready){throw 'Isolated database did not start.'}
    docker run -d --name $backend --network $network --network-alias backend --memory 1024m -p 127.0.0.1:18080:8080 -e JAVA_TOOL_OPTIONS=-Xmx512m -e SPRING_PROFILES_ACTIVE=prod -e DB_HOST=db -e DB_PORT=5432 -e DB_USER=audit -e DB_NAME=audit -e DB_PASSWORD -e REDIS_HOST=redis -e JWT_SECRET -e 'CORS_ALLOWED_ORIGINS=https://pathwise.example,https://localhost:18443' -e JOB_SOURCE_INITIAL_DELAY_MS=3600000 -e GREENHOUSE_BOARDS= -e LEVER_BOARDS= -e ASHBY_BOARDS= -e RSS_FEEDS= -e COMPENSATION_ENRICHMENT_ENABLED=false -e ACCOUNT_MAIL_ENABLED=false -e AI_ENABLED=false -e RESUME_AI_ENABLED=false -e RESUME_PDF_ENABLED=false @pdfArgs $BackendImage | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot start production backend image.'};$created+=$backend
    if($PdfWorkerImage){docker network connect $pdfNetwork $backend;if($LASTEXITCODE -ne 0){throw 'Cannot connect the API to its private PDF worker.'}}
    $ready=$false
    $startup=[Diagnostics.Stopwatch]::StartNew()
    while($startup.Elapsed.TotalSeconds -lt $StartupTimeoutSeconds) {try{$health=Invoke-RestMethod 'http://127.0.0.1:18080/actuator/health' -TimeoutSec 2;if($health.status -eq 'UP'){$ready=$true;break}}catch{};Start-Sleep -Seconds 2}
    if(!$ready){docker logs --tail 35 $backend;throw 'Production backend health failed.'}
    if($health.PSObject.Properties.Name -contains 'components'){throw 'Public health exposed protected details.'}
    if($BrowserSuite -or $BrowserOnly){
        Get-Content -Raw -LiteralPath (Join-Path $root 'deployment/test/browser-catalog.sql') | docker exec -i $db psql -X -U audit -d audit -v ON_ERROR_STOP=1 | Out-Null
        if($LASTEXITCODE -ne 0){throw 'Cannot seed the disposable browser catalog.'}
    }
    docker run -d --name $frontend --network $network --network-alias frontend -p 127.0.0.1:18088:80 $FrontendImage | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot start production frontend image.'};$created+=$frontend
    Start-Sleep -Seconds 2
    $html=Invoke-WebRequest 'http://127.0.0.1:18088/' -TimeoutSec 10
    if($html.StatusCode -ne 200){throw 'Frontend did not respond.'}
    $page=Invoke-RestMethod 'http://127.0.0.1:18088/api/v1/jobs/search?limit=1' -TimeoutSec 10
    if($null -eq $page.totalElements){throw 'Same-origin API proxy failed.'}
    $body=@{email='smoke@example.test';password='Synthetic-Smoke-Password1';name='Smoke user'} | ConvertTo-Json
    $registration=Invoke-WebRequest 'http://127.0.0.1:18088/api/v1/auth/register' -Method Post -Body $body -ContentType 'application/json'
    $auth=$registration.Content | ConvertFrom-Json
    $setCookie=($registration.Headers['Set-Cookie'] -join '; ')
    foreach($attribute in @('HttpOnly','Secure','SameSite=Strict','Path=/api/v1/auth')){if(!$setCookie.Contains($attribute)){throw "Session cookie is missing $attribute."}}
    if($auth.refreshToken){throw 'Refresh credential was exposed in JSON.'}
    $cookie=$setCookie.Split(';')[0]
    # Header-level HTTP smoke only: real Secure-cookie behavior still requires TLS staging.
    Invoke-CatalogBurst
    $rotated=Invoke-WebRequest 'http://127.0.0.1:18088/api/v1/auth/refresh' -Method Post -Body '{}' -ContentType 'application/json' -Headers @{Origin='https://pathwise.example';Cookie=$cookie}
    if($rotated.StatusCode -ne 200){throw 'Same-origin refresh proxy failed.'}
    $replay=Invoke-WebRequest 'http://127.0.0.1:18088/api/v1/auth/refresh' -Method Post -Body '{}' -ContentType 'application/json' -Headers @{Origin='https://pathwise.example';Cookie=$cookie} -SkipHttpErrorCheck
    if($replay.StatusCode -ne 401){throw 'Used refresh credential was accepted.'}
    $revoked=Invoke-WebRequest 'http://127.0.0.1:18080/api/v1/profile' -Headers @{Authorization="Bearer $($auth.accessToken)"} -SkipHttpErrorCheck
    if($revoked.StatusCode -ne 401){throw 'Replayed session still has access at the backend.'}
    $login=Invoke-WebRequest 'http://127.0.0.1:18080/api/v1/auth/login' -Method Post -Body $body -ContentType 'application/json'
    $active=$login.Content | ConvertFrom-Json
    $activeCookie=($login.Headers['Set-Cookie'] -join '; ').Split(';')[0]
    Start-Sleep -Seconds 5
    Invoke-CatalogBurst
    $loggedOut=Invoke-WebRequest 'http://127.0.0.1:18088/api/v1/auth/logout' -Method Post -Body '{}' -ContentType 'application/json' -Headers @{Origin='https://pathwise.example';Cookie=$activeCookie;Authorization="Bearer $($active.accessToken)"}
    if($loggedOut.StatusCode -ne 204){throw 'Sign-out was blocked after a catalog burst.'}
    $signedOut=Invoke-WebRequest 'http://127.0.0.1:18080/api/v1/profile' -Headers @{Authorization="Bearer $($active.accessToken)"} -SkipHttpErrorCheck
    if($signedOut.StatusCode -ne 401){throw 'Sign-out did not revoke the active session.'}
    Start-Sleep -Seconds 5
    $auth=Invoke-RestMethod 'http://127.0.0.1:18080/api/v1/auth/login' -Method Post -Body $body -ContentType 'application/json'
    $headers=@{Authorization="Bearer $($auth.accessToken)"}
    $resumeBody=@{title='Container resume';content='Confirmed structured resume';design=@{template='MODERN';fullName='Fixture Candidate';headline='Operations coordinator';contact='India';sections=@(@{heading='Experience';body='- Prepared supplier reports.'})}} | ConvertTo-Json -Depth 8
    $resume=Invoke-RestMethod 'http://127.0.0.1:18088/api/v1/resumes' -Method Post -Headers $headers -Body $resumeBody -ContentType 'application/json'
    if($resume.design.template -ne 'MODERN' -or !$resume.content.Contains('Prepared supplier reports')){throw 'Structured resume persistence failed.'}
    $root=Split-Path -Parent $PSScriptRoot
    $pdfPath=Join-Path $root 'target/container-structured-resume.pdf'
    $docxPath=Join-Path $root 'target/container-structured-resume.docx'
    Invoke-WebRequest "http://127.0.0.1:18088/api/v1/resumes/$($resume.id)/document/pdf?revision=$($resume.revision)" -Headers $headers -OutFile $pdfPath
    Invoke-WebRequest "http://127.0.0.1:18088/api/v1/resumes/$($resume.id)/document/docx?revision=$($resume.revision)" -Headers $headers -OutFile $docxPath
    if([Text.Encoding]::ASCII.GetString([IO.File]::ReadAllBytes($pdfPath),0,5) -ne '%PDF-' -or [Text.Encoding]::ASCII.GetString([IO.File]::ReadAllBytes($docxPath),0,2) -ne 'PK'){throw 'Network-free production PDF/DOCX export failed.'}
    $denied=Invoke-WebRequest 'http://127.0.0.1:18080/api/v1/job-sources/refresh' -Method Post -Headers $headers -SkipHttpErrorCheck
    if($denied.StatusCode -ne 403){throw "Expected ordinary-user denial 403; received $($denied.StatusCode)."}
    'UPDATE users SET role=''ADMIN'' WHERE email=''smoke@example.test'';' | docker exec -i $db psql -U audit -d audit -v ON_ERROR_STOP=1 | Out-Null
    $auth=Invoke-RestMethod 'http://127.0.0.1:18080/api/v1/auth/login' -Method Post -Body $body -ContentType 'application/json'
    $headers=@{Authorization="Bearer $($auth.accessToken)"}
    $docs=Invoke-RestMethod 'http://127.0.0.1:18080/v3/api-docs' -Headers $headers -TimeoutSec 20
    if(!$docs.openapi){throw 'OpenAPI generation failed.'}
    docker exec $backend curl --fail --silent --output /dev/null http://localhost:8080/actuator/health
    if($LASTEXITCODE -ne 0){throw 'Container health executable failed.'}
    $caddyfile=Join-Path (Split-Path -Parent $PSScriptRoot) 'deployment/Caddyfile'
    if($BrowserSuite -or $BrowserOnly){
        $fixtureCaddy=New-TemporaryFile
        $configuration=Get-Content -LiteralPath $caddyfile -Raw
        $fixtureProxy=@'
    @fixture {
        path /api/v1/*
        header_regexp X-Pathwise-Test-IP ^198\.(18|19)\.[0-9]{1,3}\.[0-9]{1,3}$
    }
    reverse_proxy @fixture frontend:80 {
        header_up X-Forwarded-For {http.request.header.X-Pathwise-Test-IP}
        header_up -X-Pathwise-Test-IP
    }
    reverse_proxy frontend:80
'@
        [IO.File]::WriteAllText($fixtureCaddy.FullName,$configuration.Replace('    reverse_proxy frontend:80',$fixtureProxy))
        $caddyfile=$fixtureCaddy.FullName
    }
    docker run -d --name $edge --network $network -p 127.0.0.1:18443:443 --tmpfs /data:rw,noexec,nosuid,nodev,size=32m --tmpfs /config:rw,noexec,nosuid,nodev,size=8m -e APP_DOMAIN=localhost -e ACME_EMAIL=fixture@example.test -v "${caddyfile}:/etc/caddy/Caddyfile:ro" caddy:2-alpine@sha256:eb4d35b7452d1ab6171fbdbe8d9275b2301dad6dad92115d91e19fb9b24d510f | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot start owned TLS edge.'};$created+=$edge
    $tlsReady=$false
    for($i=0;$i -lt 20;$i++){try{if((Invoke-WebRequest 'https://localhost:18443/' -SkipCertificateCheck -TimeoutSec 3).StatusCode -eq 200){$tlsReady=$true;break}}catch{};Start-Sleep -Seconds 1}
    if(!$tlsReady){docker logs --tail 20 $edge;throw 'Owned TLS edge did not become ready.'}
    if($BrowserOnly){
        Invoke-BrowserSuite $auth.accessToken
        return
    }
    $env:CAPACITY_BASE_URL='http://127.0.0.1:18080'
    Push-Location (Join-Path $root 'frontend')
    try{node checks/read-capacity.mjs;$capacityPassed=$LASTEXITCODE -eq 0}finally{Pop-Location;Remove-Item Env:CAPACITY_BASE_URL -ErrorAction SilentlyContinue}
    $env:TLS_SMOKE_BASE_URL='https://localhost:18443'
    if($PdfWorkerImage){$env:TLS_SMOKE_PDF_WORKER='true'}
    Push-Location (Join-Path (Split-Path -Parent $PSScriptRoot) 'frontend')
    try{node checks/tls-session.mjs;if($LASTEXITCODE -ne 0){throw 'Owned TLS browser verification failed.'}}finally{Pop-Location;Remove-Item Env:TLS_SMOKE_BASE_URL,Env:TLS_SMOKE_PDF_WORKER -ErrorAction SilentlyContinue}
    if($PdfWorkerImage){
        docker stop $pdfWorker | Out-Null
        $fixture=Invoke-RestMethod 'http://127.0.0.1:18080/api/v1/resumes' -Method Post -Headers $headers -ContentType 'application/json' -Body (@{title='Worker outage fixture';format='LATEX';latexSource=[IO.File]::ReadAllText((Join-Path $root 'src/test/resources/resume-template.tex'));content='Source extracted by server'}|ConvertTo-Json)
        $item=Invoke-RestMethod 'http://127.0.0.1:18080/api/v1/workspace/items' -Method Post -Headers $headers -ContentType 'application/json' -Body (@{kind='RESUME_VERSION';title='Outage snapshot';resumeId=$fixture.id;content=$fixture.content;expectedOriginalContent=$fixture.content}|ConvertTo-Json)
        $item=Invoke-RestMethod "http://127.0.0.1:18080/api/v1/workspace/items/$($item.id)/approve" -Method Post -Headers $headers -ContentType 'application/json' -Body (@{content=$item.content;revision=$item.revision}|ConvertTo-Json)
        $exportUrl="http://127.0.0.1:18080/api/v1/resume-studio/versions/$($item.id)/pdf?revision=$($item.revision)"
        $failed=Invoke-WebRequest $exportUrl -Headers $headers -SkipHttpErrorCheck
        if($failed.StatusCode -ne 503){throw 'Stopped PDF worker did not return a recoverable 503.'}
        docker start $pdfWorker | Out-Null
        $rendererReady=$false
        for($i=0;$i -lt 30;$i++){docker exec $pdfWorker curl --fail --silent --max-time 2 http://127.0.0.1:8091/health *> $null;if($LASTEXITCODE -eq 0){$rendererReady=$true;break};Start-Sleep -Seconds 2}
        if(!$rendererReady){throw 'The PDF worker did not recover after restart.'}
        Invoke-WebRequest $exportUrl -Headers $headers -OutFile (Join-Path $root 'target/container-remote-latex.pdf')
        Write-Output 'Remote PDF outage/restart passed using the same approved revision.'
    }
    $previousExtensionSite=$env:PATHWISE_EXTENSION_SITE
    try {
        $env:PATHWISE_EXTENSION_SITE='https://localhost:18443'
        node --test --test-name-pattern 'connected defaults' (Join-Path $root 'extension/test/autofill.test.mjs')
        if($LASTEXITCODE -ne 0){throw 'Owned HTTPS connected-extension verification failed.'}
        node --test (Join-Path $root 'extension/test/profile-links.test.mjs')
        if($LASTEXITCODE -ne 0){throw 'Owned HTTPS profile link autofill verification failed.'}
    } finally {if($null -eq $previousExtensionSite){Remove-Item Env:PATHWISE_EXTENSION_SITE -ErrorAction SilentlyContinue}else{$env:PATHWISE_EXTENSION_SITE=$previousExtensionSite}}
    docker stop $redis | Out-Null
    $unready=Invoke-WebRequest 'http://127.0.0.1:18080/actuator/health/readiness' -SkipHttpErrorCheck
    if($unready.StatusCode -ne 503){throw 'Shared-store outage did not remove readiness.'}
    $blocked=Invoke-WebRequest 'http://127.0.0.1:18080/api/v1/resumes' -Method Post -Headers $headers -Body $resumeBody -ContentType 'application/json' -SkipHttpErrorCheck
    if($blocked.StatusCode -ne 503){throw 'Shared-store outage did not fail closed for private writes.'}
    $safeRead=Invoke-WebRequest 'http://127.0.0.1:18080/api/v1/jobs/search?limit=1' -SkipHttpErrorCheck
    if($safeRead.StatusCode -ne 200){throw 'Bounded public reads did not survive the shared-store outage.'}
    docker start $redis | Out-Null
    $recovered=$false
    for($i=0;$i -lt 20;$i++){try{if((Invoke-WebRequest 'http://127.0.0.1:18080/actuator/health/readiness').StatusCode -eq 200){$recovered=$true;break}}catch{};Start-Sleep -Seconds 1}
    if(!$recovered){throw 'Readiness did not recover after the shared store restarted.'}
    @'
INSERT INTO jobs (title, company, location, source, source_job_id)
SELECT 'Owned pagination fixture ' || i, 'Owned pagination fixture', 'India', 'pagination_fixture', i::text
FROM generate_series(1,10050) i;
'@ | docker exec -i $db psql -U audit -d audit -v ON_ERROR_STOP=1 | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot seed the isolated pagination catalog.'}
    foreach($route in @('jobs/search','discovery/page')){
        $url="http://127.0.0.1:18080/api/v1/${route}?source=pagination_fixture&active=true&limit=24"
        $first=Invoke-RestMethod "${url}&offset=9984" -Headers $headers
        $next=Invoke-RestMethod "${url}&offset=10008" -Headers $headers
        $last=Invoke-RestMethod "${url}&offset=10032" -Headers $headers
        if($first.items.Count -ne 24 -or !$first.hasNext -or $next.items.Count -ne 24 -or !$next.hasNext -or $last.items.Count -ne 18 -or $last.hasNext){throw "Paging contract failed for $route."}
        if(@(($first.items+$next.items+$last.items).id | Sort-Object -Unique).Count -ne 66){throw "Paging returned overlapping IDs for $route in a stable catalog."}
    }
    $application=Invoke-RestMethod "http://127.0.0.1:18080/api/v1/applications?jobId=$($first.items[0].id)" -Method Post -Headers $headers
    $applicationUrl="http://127.0.0.1:18080/api/v1/applications/$($application.id)"
    Invoke-RestMethod $applicationUrl -Method Patch -Headers $headers -ContentType 'application/json' -Body '{"notes":"Before","recruiter":"Fixture","tags":"Priority","followUpDate":"2030-01-04"}' | Out-Null
    $patched=Invoke-RestMethod $applicationUrl -Method Patch -Headers $headers -ContentType 'application/json' -Body '{"notes":"After"}'
    if($patched.notes -ne 'After' -or $patched.recruiter -ne 'Fixture' -or $patched.tags -ne 'Priority' -or $patched.followUpDate -ne '2030-01-04'){throw 'The tracker PATCH discarded omitted fields.'}
    $cleared=Invoke-RestMethod $applicationUrl -Method Patch -Headers $headers -ContentType 'application/json' -Body '{"recruiter":null}'
    if($null -ne $cleared.recruiter -or $cleared.notes -ne 'After'){throw 'The tracker PATCH failed to clear only the supplied field.'}
    docker restart --time 40 $db | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Could not restart the isolated database.'}
    $ready=$false
    for($i=0;$i -lt 25;$i++){
        docker exec $db pg_isready -U audit -d audit *> $null
        if($LASTEXITCODE -eq 0){$ready=$true;break}
        Start-Sleep -Seconds 2
    }
    if(!$ready){throw 'The isolated database did not recover.'}
    docker restart --time 45 $backend | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Could not restart the isolated API.'}
    $ready=$false
    $startup=[Diagnostics.Stopwatch]::StartNew()
    while($startup.Elapsed.TotalSeconds -lt $StartupTimeoutSeconds){
        try{if((Invoke-RestMethod 'http://127.0.0.1:18080/actuator/health/readiness' -TimeoutSec 2).status -eq 'UP'){$ready=$true;break}}catch{}
        Start-Sleep -Seconds 2
    }
    if(!$ready){throw 'The isolated API did not recover after restart.'}
    $persisted=Invoke-RestMethod $applicationUrl -Headers $headers
    if($persisted.notes -ne 'After' -or $persisted.followUpDate -ne '2030-01-04'){throw 'Restart lost the saved application.'}
    Write-Output 'Production container smoke passed: fresh migrations, paging beyond 10,000, sessions under catalog load, role permissions, HTTPS browser, Redis recovery, and persisted data after database and API restart.'
    if($BrowserSuite){
        $auth=Invoke-RestMethod 'http://127.0.0.1:18080/api/v1/auth/login' -Method Post -Body $body -ContentType 'application/json'
        Invoke-BrowserSuite $auth.accessToken
    }
    if(!$capacityPassed){throw 'Bounded production-container read journeys failed.'}
} finally {
    foreach($container in $created){docker rm -f $container | Out-Null}
    if($fixtureCaddy){Remove-Item -LiteralPath $fixtureCaddy.FullName -ErrorAction SilentlyContinue}
    docker volume rm $dbVolume $redisVolume 2>$null | Out-Null
    docker network rm $network | Out-Null
    if($PdfWorkerImage){docker network rm $pdfNetwork | Out-Null}
    if($null -eq $priorPdfSecret){Remove-Item Env:RESUME_PDF_WORKER_SECRET -ErrorAction SilentlyContinue}else{$env:RESUME_PDF_WORKER_SECRET=$priorPdfSecret}
    # Only the GUID-named fixture volumes were mounted or removed.
}
