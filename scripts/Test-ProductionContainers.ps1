$ErrorActionPreference='Stop'
$suffix=[Guid]::NewGuid().ToString('N').Substring(0,8)
$network="pathwise-audit-$suffix"
$db="pathwise-audit-db-$suffix"
$redis="pathwise-audit-redis-$suffix"
$backend="pathwise-audit-api-$suffix"
$frontend="pathwise-audit-web-$suffix"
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
    for($i=0;$i -lt 20;$i++){docker exec $db pg_isready -U audit -d audit *> $null;if($LASTEXITCODE -eq 0){$ready=$true;break};Start-Sleep -Seconds 2}
    if(!$ready){throw 'Isolated database did not start.'}
    docker run -d --name $backend --network $network --network-alias backend -p 127.0.0.1:18080:8080 -e SPRING_PROFILES_ACTIVE=prod -e DB_HOST=db -e DB_PORT=5432 -e DB_USER=audit -e DB_NAME=audit -e DB_PASSWORD -e REDIS_HOST=redis -e JWT_SECRET -e CORS_ALLOWED_ORIGINS=https://pathwise.example -e AI_ENABLED=false -e RESUME_AI_ENABLED=false -e RESUME_PDF_ENABLED=false pathwise-backend:audit | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot start production backend image.'};$created+=$backend
    $ready=$false
    for($i=0;$i -lt 40;$i++) {try{$health=Invoke-RestMethod 'http://127.0.0.1:18080/actuator/health' -TimeoutSec 2;if($health.status -eq 'UP'){$ready=$true;break}}catch{};Start-Sleep -Seconds 2}
    if(!$ready){docker logs --tail 35 $backend;throw 'Production backend health failed.'}
    if($health.PSObject.Properties.Name -contains 'components'){throw 'Public health exposed protected details.'}
    docker run -d --name $frontend --network $network -p 127.0.0.1:18088:80 pathwise-frontend:audit | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot start production frontend image.'};$created+=$frontend
    Start-Sleep -Seconds 2
    $html=Invoke-WebRequest 'http://127.0.0.1:18088/' -TimeoutSec 10
    if($html.StatusCode -ne 200){throw 'Frontend did not respond.'}
    $page=Invoke-RestMethod 'http://127.0.0.1:18088/api/v1/jobs/search?limit=1' -TimeoutSec 10
    if($null -eq $page.totalElements){throw 'Same-origin API proxy failed.'}
    $body=@{email='smoke@example.test';password='Synthetic-Smoke-Password1';name='Smoke user'} | ConvertTo-Json
    $auth=Invoke-RestMethod 'http://127.0.0.1:18080/api/v1/auth/register' -Method Post -Body $body -ContentType 'application/json'
    $headers=@{Authorization="Bearer $($auth.accessToken)"}
    $denied=Invoke-WebRequest 'http://127.0.0.1:18080/api/v1/job-sources/refresh' -Method Post -Headers $headers -SkipHttpErrorCheck
    if($denied.StatusCode -ne 403){throw "Expected ordinary-user denial 403; received $($denied.StatusCode)."}
    'UPDATE users SET role=''ADMIN'' WHERE email=''smoke@example.test'';' | docker exec -i $db psql -U audit -d audit -v ON_ERROR_STOP=1 | Out-Null
    $auth=Invoke-RestMethod 'http://127.0.0.1:18080/api/v1/auth/login' -Method Post -Body $body -ContentType 'application/json'
    $headers=@{Authorization="Bearer $($auth.accessToken)"}
    $docs=Invoke-RestMethod 'http://127.0.0.1:18080/v3/api-docs' -Headers $headers -TimeoutSec 20
    if(!$docs.openapi){throw 'OpenAPI generation failed.'}
    docker exec $backend curl --fail --silent --output /dev/null http://localhost:8080/actuator/health
    if($LASTEXITCODE -ne 0){throw 'Container health executable failed.'}
    Write-Output 'Production container smoke passed: fresh migrations, health privacy, same-origin API, USER denial and ADMIN OpenAPI.'
} finally {
    foreach($container in $created){docker rm -f $container | Out-Null}
    docker network rm $network | Out-Null
    # Test databases lived only in tmpfs. Existing databases and volumes were never mounted.
}
