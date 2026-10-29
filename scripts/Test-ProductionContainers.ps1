param([string]$BackendImage='pathwise-backend:audit',[string]$FrontendImage='pathwise-frontend:audit',[ValidateRange(30,300)][int]$StartupTimeoutSeconds=180)
$ErrorActionPreference='Stop'
$suffix=[Guid]::NewGuid().ToString('N').Substring(0,8)
$network="pathwise-audit-$suffix"
$db="pathwise-audit-db-$suffix"
$redis="pathwise-audit-redis-$suffix"
$backend="pathwise-audit-api-$suffix"
$frontend="pathwise-audit-web-$suffix"
$edge="pathwise-audit-edge-$suffix"
$env:POSTGRES_PASSWORD=[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(48))
$env:DB_PASSWORD=$env:POSTGRES_PASSWORD
$env:JWT_SECRET=[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(64))
$created=@()
try {
    docker network create $network | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot create isolated test network.'}
    docker run -d --name $db --network $network --network-alias db --tmpfs /var/lib/postgresql/data:rw,size=256m -e POSTGRES_USER=audit -e POSTGRES_DB=audit -e POSTGRES_PASSWORD postgres:15-alpine | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot start isolated database.'};$created+=$db
    docker run -d --name $redis --network $network --network-alias redis --tmpfs /data:rw,size=32m redis:7-alpine | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot start isolated Redis.'};$created+=$redis
    $ready=$false
    for($i=0;$i -lt 20;$i++){docker exec $db psql -XAt -U audit -d audit -c 'SELECT 1' *> $null;if($LASTEXITCODE -eq 0){$ready=$true;break};Start-Sleep -Seconds 2}
    if(!$ready){throw 'Isolated database did not start.'}
    docker run -d --name $backend --network $network --network-alias backend --memory 1024m -p 127.0.0.1:18080:8080 -e JAVA_TOOL_OPTIONS=-Xmx512m -e SPRING_PROFILES_ACTIVE=prod -e DB_HOST=db -e DB_PORT=5432 -e DB_USER=audit -e DB_NAME=audit -e DB_PASSWORD -e REDIS_HOST=redis -e JWT_SECRET -e 'CORS_ALLOWED_ORIGINS=https://pathwise.example,https://localhost:18443' -e JOB_SOURCE_INITIAL_DELAY_MS=3600000 -e AI_ENABLED=false -e RESUME_AI_ENABLED=false -e RESUME_PDF_ENABLED=false $BackendImage | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot start production backend image.'};$created+=$backend
    $ready=$false
    $startup=[Diagnostics.Stopwatch]::StartNew()
    while($startup.Elapsed.TotalSeconds -lt $StartupTimeoutSeconds) {try{$health=Invoke-RestMethod 'http://127.0.0.1:18080/actuator/health' -TimeoutSec 2;if($health.status -eq 'UP'){$ready=$true;break}}catch{};Start-Sleep -Seconds 2}
    if(!$ready){docker logs --tail 35 $backend;throw 'Production backend health failed.'}
    if($health.PSObject.Properties.Name -contains 'components'){throw 'Public health exposed protected details.'}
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
    $rotated=Invoke-WebRequest 'http://127.0.0.1:18088/api/v1/auth/refresh' -Method Post -Body '{}' -ContentType 'application/json' -Headers @{Origin='https://pathwise.example';Cookie=$cookie}
    if($rotated.StatusCode -ne 200){throw 'Same-origin refresh proxy failed.'}
    $replay=Invoke-WebRequest 'http://127.0.0.1:18088/api/v1/auth/refresh' -Method Post -Body '{}' -ContentType 'application/json' -Headers @{Origin='https://pathwise.example';Cookie=$cookie} -SkipHttpErrorCheck
    if($replay.StatusCode -ne 401){throw 'Used refresh credential was accepted.'}
    $revoked=Invoke-WebRequest 'http://127.0.0.1:18088/api/v1/profile' -Headers @{Authorization="Bearer $($auth.accessToken)"} -SkipHttpErrorCheck
    if($revoked.StatusCode -ne 401){throw 'Replayed session still has access.'}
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
    docker run -d --name $edge --network $network -p 127.0.0.1:18443:443 --tmpfs /data:rw,noexec,nosuid,nodev,size=32m --tmpfs /config:rw,noexec,nosuid,nodev,size=8m -e APP_DOMAIN=localhost -e ACME_EMAIL=fixture@example.test -v "${caddyfile}:/etc/caddy/Caddyfile:ro" caddy:2-alpine@sha256:eb4d35b7452d1ab6171fbdbe8d9275b2301dad6dad92115d91e19fb9b24d510f | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot start owned TLS edge.'};$created+=$edge
    $tlsReady=$false
    for($i=0;$i -lt 20;$i++){try{if((Invoke-WebRequest 'https://localhost:18443/' -SkipCertificateCheck -TimeoutSec 3).StatusCode -eq 200){$tlsReady=$true;break}}catch{};Start-Sleep -Seconds 1}
    if(!$tlsReady){docker logs --tail 20 $edge;throw 'Owned TLS edge did not become ready.'}
    $env:TLS_SMOKE_BASE_URL='https://localhost:18443'
    Push-Location (Join-Path (Split-Path -Parent $PSScriptRoot) 'frontend')
    try{node checks/tls-session.mjs;if($LASTEXITCODE -ne 0){throw 'Owned TLS browser verification failed.'}}finally{Pop-Location;Remove-Item Env:TLS_SMOKE_BASE_URL -ErrorAction SilentlyContinue}
    $previousExtensionSite=$env:PATHWISE_EXTENSION_SITE
    try {
        $env:PATHWISE_EXTENSION_SITE='https://localhost:18443'
        node --test --test-name-pattern 'connected defaults' (Join-Path $root 'extension/test/autofill.test.mjs')
        if($LASTEXITCODE -ne 0){throw 'Owned HTTPS connected-extension verification failed.'}
    } finally {if($null -eq $previousExtensionSite){Remove-Item Env:PATHWISE_EXTENSION_SITE -ErrorAction SilentlyContinue}else{$env:PATHWISE_EXTENSION_SITE=$previousExtensionSite}}
    Write-Output 'Production container smoke passed: fresh migrations, health privacy, same-origin API/cookie rotation/replay revocation, USER denial, ADMIN OpenAPI and actual HTTPS browser cookies. Public DNS/CA deployment remains required.'
} finally {
    foreach($container in $created){docker rm -f $container | Out-Null}
    docker network rm $network | Out-Null
    # Test databases lived only in tmpfs. Existing databases and volumes were never mounted.
}
