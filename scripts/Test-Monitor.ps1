$ErrorActionPreference='Stop'
$suffix=[Guid]::NewGuid().ToString('N').Substring(0,10)
$network="pathwise-monitor-$suffix";$database="pathwise-monitor-db-$suffix";$fixture="pathwise-monitor-web-$suffix"
$state="pathwise-monitor-state-$suffix";$backups="pathwise-monitor-backups-$suffix"
$env:PGPASSWORD=[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32));$env:POSTGRES_PASSWORD=$env:PGPASSWORD
$created=@()
function Check-Monitor{
    docker run --rm --network $network --read-only --tmpfs /tmp:rw,noexec,nosuid,nodev,size=16m -v "${backups}:/backups:ro" -v "${state}:/state" -e "PGHOST=$database" -e PGUSER=audit -e PGDATABASE=audit -e PGPASSWORD -e READINESS_URL=http://fixture:9080/ready -e MONITOR_WEBHOOK_URL=http://fixture:9080/hook -e ACCOUNT_MAIL_ENABLED=true -e MONITOR_TEST_ALLOW_HTTP=true -e MONITOR_ONCE=true --entrypoint /opt/pathwise-operations/monitor.sh pathwise-operations:audit
    if($LASTEXITCODE -ne 0){throw 'Owned monitoring check failed.'}
}
function Fixture([string]$Code){$result=docker exec $fixture node -e $Code;if($LASTEXITCODE -ne 0){throw 'Owned HTTP fixture failed.'};return $result}
function Deliveries{return @( (Fixture 'fetch("http://localhost:9080/deliveries").then(r=>r.json()).then(data=>console.log(JSON.stringify(data)))') | ConvertFrom-Json )}
try{
    docker network create $network | Out-Null
    docker run -d --name $database --network $network --tmpfs /var/lib/postgresql/data:rw,size=128m -e POSTGRES_USER=audit -e POSTGRES_DB=audit -e POSTGRES_PASSWORD postgres:15-alpine | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot start owned monitor database.'};$created+=$database
    $ready=$false;for($i=0;$i -lt 30;$i++){docker exec $database psql -XAt -U audit -d audit -c 'SELECT 1' *> $null;if($LASTEXITCODE -eq 0){$ready=$true;break};Start-Sleep -Seconds 1};if(!$ready){throw 'Monitor database did not start.'}
    'CREATE TABLE job_source_syncs(source VARCHAR(80),consecutive_failures INTEGER,last_success_at TIMESTAMPTZ,last_attempt_at TIMESTAMPTZ); INSERT INTO job_source_syncs VALUES(''fixture'',0,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP);' | docker exec -i $database psql -X -U audit -d audit -v ON_ERROR_STOP=1 | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot seed source-health fixture.'}
    'CREATE TABLE outbound_emails(state VARCHAR(24),created_at TIMESTAMPTZ,next_attempt_at TIMESTAMPTZ);' | docker exec -i $database psql -X -U audit -d audit -v ON_ERROR_STOP=1 | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot initialize the synthetic mail-queue fixture.'}
    $file=Join-Path (Split-Path -Parent $PSScriptRoot) 'deployment/test/monitor-fixture.mjs'
    docker run -d --name $fixture --network $network --network-alias fixture -v "${file}:/fixture.mjs:ro" node:24-alpine node /fixture.mjs | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot start owned webhook fixture.'};$created+=$fixture
    docker volume create $state | Out-Null;docker volume create $backups | Out-Null
    docker run --rm --user 0 -v "${state}:/state" -v "${backups}:/backups" --entrypoint bash pathwise-operations:audit -c 'date -u +%s > /backups/last-backup-at; date -u +%s > /backups/last-ledger-at; chown -R 10001:10001 /state /backups' | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot initialize private fixture status.'}
    Check-Monitor;if((Deliveries).Count -ne 0){throw 'Initial healthy state sent a notification.'}
    $null=Fixture 'fetch("http://localhost:9080/control",{method:"POST",body:JSON.stringify({ready:false})}).then(r=>r.text()).then(console.log)'
    Check-Monitor;Check-Monitor;$events=Deliveries
    if($events.Count -ne 1 -or $events[0].payload.state -ne 'unhealthy/healthy/healthy/healthy'){throw 'Health failure notification or duplicate suppression failed.'}
    $null=Fixture 'fetch("http://localhost:9080/control",{method:"POST",body:JSON.stringify({ready:true})}).then(r=>r.text()).then(console.log)'
    'UPDATE job_source_syncs SET consecutive_failures=3;' | docker exec -i $database psql -X -U audit -d audit -v ON_ERROR_STOP=1 | Out-Null
    Check-Monitor;if((Deliveries).Count -ne 2){throw 'Source failure was not reported.'}
    'UPDATE job_source_syncs SET consecutive_failures=0;' | docker exec -i $database psql -X -U audit -d audit -v ON_ERROR_STOP=1 | Out-Null
    Check-Monitor;if((Deliveries).Count -ne 3){throw 'Recovery was not reported.'}
    $null=Fixture 'fetch("http://localhost:9080/control",{method:"POST",body:JSON.stringify({ready:false,accept:false})}).then(r=>r.text()).then(console.log)'
    Check-Monitor
    $null=Fixture 'fetch("http://localhost:9080/control",{method:"POST",body:JSON.stringify({accept:true})}).then(r=>r.text()).then(console.log)'
    Check-Monitor;$events=Deliveries
    if($events.Count -ne 5 -or $events[3].id -ne $events[4].id -or !$events[4].accepted){throw 'Failed webhook retry did not retain its event identity.'}
    $null=Fixture 'fetch("http://localhost:9080/control",{method:"POST",body:JSON.stringify({ready:true})}).then(r=>r.text()).then(console.log)'
    "INSERT INTO outbound_emails VALUES('PENDING',CURRENT_TIMESTAMP-INTERVAL '15 minutes',CURRENT_TIMESTAMP);" | docker exec -i $database psql -X -U audit -d audit -v ON_ERROR_STOP=1 | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot seed the synthetic mail backlog.'}
    Check-Monitor;$events=Deliveries
    if($events.Count -ne 6 -or $events[5].payload.state -ne 'healthy/healthy/healthy/unhealthy' -or $events[5].payload.mailQueueIssues -ne 1){throw 'An overdue mail item did not trigger the operational alert.'}
    "UPDATE outbound_emails SET state='SENT';" | docker exec -i $database psql -X -U audit -d audit -v ON_ERROR_STOP=1 | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot mark the synthetic mail item sent.'}
    Check-Monitor;$events=Deliveries
    if($events.Count -ne 7 -or $events[6].payload.mailQueueIssues -ne 0){throw 'Mail queue recovery was not reported.'}
    if(($events | ConvertTo-Json -Depth 8) -match 'password|token|email|resume'){throw 'Operational alerts included private candidate fields.'}
    Write-Output 'Monitoring passed: quiet initial health, failure/recovery, source and mail backlog alerts, unchanged-state suppression and retry identity. All notifications used an owned HTTP fixture.'
}finally{
    foreach($container in $created){docker rm -f $container | Out-Null}
    foreach($volume in @($state,$backups)){docker volume rm $volume *> $null}
    docker network rm $network *> $null
    Remove-Item Env:PGPASSWORD,Env:POSTGRES_PASSWORD -ErrorAction SilentlyContinue
}
