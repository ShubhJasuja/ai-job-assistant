param([string]$ReportPath='target/live-source-verification.json')
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
if((Invoke-RestMethod 'http://127.0.0.1:8080/actuator/health' -TimeoutSec 10).status -ne 'UP'){throw 'The local backend must be healthy.'}
$email='source-check-'+[Guid]::NewGuid().ToString('N')+'@example.test'
$body=@{email=$email;password=('Fixture-'+[Guid]::NewGuid().ToString('N')+'-Password1');name='Temporary source verification administrator'} | ConvertTo-Json
$null=Invoke-RestMethod 'http://127.0.0.1:8080/api/v1/auth/register' -Method Post -ContentType 'application/json' -Body $body -TimeoutSec 15
$sql="UPDATE users SET role='ADMIN' WHERE email='$email';"
$sql | docker exec -i job_assistant_db sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"' | Out-Null
if($LASTEXITCODE -ne 0){throw 'Could not authorize the synthetic source-verification account.'}
try{
    $auth=Invoke-RestMethod 'http://127.0.0.1:8080/api/v1/auth/login' -Method Post -ContentType 'application/json' -Body $body -TimeoutSec 15
    $timer=[System.Diagnostics.Stopwatch]::StartNew()
    $summary=Invoke-RestMethod 'http://127.0.0.1:8080/api/v1/job-sources/refresh' -Method Post -Headers @{Authorization="Bearer $($auth.accessToken)"} -TimeoutSec 600
    $status=Invoke-RestMethod 'http://127.0.0.1:8080/api/v1/public/job-sources' -TimeoutSec 15
    $compensation=Invoke-RestMethod 'http://127.0.0.1:8080/api/v1/job-sources/compensation' -Headers @{Authorization="Bearer $($auth.accessToken)"} -TimeoutSec 15
    @{elapsedSeconds=[Math]::Round($timer.Elapsed.TotalSeconds,2);refresh=$summary;status=$status;compensation=$compensation} | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath (Join-Path $root $ReportPath)
    'Source refresh completed. Redacted results saved to '+$ReportPath
}finally{
    $sql="UPDATE users SET role='USER' WHERE email='$email';"
    $sql | docker exec -i job_assistant_db sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"' | Out-Null
    if($LASTEXITCODE -ne 0){Write-Warning 'Reconcile the temporary fixture role before deployment.'}
}
