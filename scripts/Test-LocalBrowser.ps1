param([string]$LogPath = 'audit-browser-verification.log', [string]$TestPattern = '')
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
if((Invoke-RestMethod 'http://127.0.0.1:8080/actuator/health' -TimeoutSec 10).status -ne 'UP'){throw 'Start the development backend, PostgreSQL and Redis before browser verification.'}
$email='audit-admin-'+[Guid]::NewGuid().ToString('N')+'@example.test'
$password='Fixture-'+[Guid]::NewGuid().ToString('N')+'-Password1'
$body=@{email=$email;password=$password;name='Temporary catalog test administrator'} | ConvertTo-Json
$null=Invoke-RestMethod 'http://127.0.0.1:8080/api/v1/auth/register' -Method Post -ContentType 'application/json' -Body $body -TimeoutSec 15
# Only the random synthetic account created above can be granted this temporary role.
$sql="UPDATE users SET role='ADMIN' WHERE email='$email';"
$sql | docker exec -i job_assistant_db sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"' | Out-Null
if($LASTEXITCODE -ne 0){throw 'Could not provision the synthetic fixture administrator.'}
try {
    $auth=Invoke-RestMethod 'http://127.0.0.1:8080/api/v1/auth/login' -Method Post -ContentType 'application/json' -Body $body -TimeoutSec 15
    $env:E2E_ADMIN_TOKEN=$auth.accessToken
    Push-Location (Join-Path $root 'frontend')
    $arguments=@('run','test:e2e','--','--workers=1')
    if($TestPattern){$arguments+=@('--grep',$TestPattern)}
    try { & npm @arguments *> (Join-Path $root $LogPath); $testExit=$LASTEXITCODE } finally { Pop-Location }
    if($testExit -ne 0){throw "Browser checks failed. See $LogPath."}
    Write-Output 'Browser checks passed.'
} finally {
    Remove-Item Env:E2E_ADMIN_TOKEN -ErrorAction SilentlyContinue
    $sql="UPDATE users SET role='USER' WHERE email='$email';"
    $sql | docker exec -i job_assistant_db sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"' | Out-Null
    if($LASTEXITCODE -ne 0){Write-Warning 'Could not revoke the synthetic fixture role; reconcile the test account before deployment.'}
}
