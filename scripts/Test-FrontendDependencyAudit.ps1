$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$relative='target/frontend-audit-test-'+[Guid]::NewGuid().ToString('N')
$directory=Join-Path $root $relative
[IO.Directory]::CreateDirectory($directory)|Out-Null
$lock=Get-Content -Raw (Join-Path $root 'frontend/package-lock.json')|ConvertFrom-Json -AsHashtable
$review=@{ecosystem='npm';package='axios';version=$lock.packages['node_modules/axios'].version;source='https://example.test/owned-advisory';status='not_applicable';reason='Owned gate fixture only';reviewBy=[DateTime]::UtcNow.AddDays(1).ToString('yyyy-MM-dd')}
$report=@{metadata=@{vulnerabilities=@{total=1}};vulnerabilities=@{axios=@{nodes=@('node_modules/axios');via=@(@{url=$review.source})}}}
function Check([string]$name,$audit,$reviews,[bool]$expected){
    $inputPath=Join-Path $directory "$name-input.json";$reviewPath=Join-Path $directory "$name-review.json"
    $audit|ConvertTo-Json -Depth 20|Set-Content $inputPath
    @{reviews=@($reviews)}|ConvertTo-Json -Depth 20|Set-Content $reviewPath
    & (Get-Process -Id $PID).Path -NoProfile -File (Join-Path $root 'scripts/Audit-FrontendDependencies.ps1') -AuditPath $inputPath -ReviewPath $reviewPath -OutputPath "$relative/$name-output.json" *> (Join-Path $directory "$name.log")
    if(($LASTEXITCODE -eq 0) -ne $expected){throw "Frontend audit gate failed case: $name"}
}
Check 'reviewed-exact-version' $report @($review) $true
Check 'unreviewed-advisory' $report @() $false
$expired=$review.Clone();$expired.reviewBy=[DateTime]::UtcNow.AddDays(-1).ToString('yyyy-MM-dd')
Check 'expired-review' $report @($expired) $false
$wrongVersion=$review.Clone();$wrongVersion.version='0.0.0-owned-fixture'
Check 'different-version' $report @($wrongVersion) $false
Check 'incomplete-response' @{error=@{message='Owned network failure'}} @($review) $false
Check 'unresolved-chain' @{metadata=$report.metadata;vulnerabilities=@{axios=@{nodes=@('node_modules/axios');via=@('missing-owned-fixture')}}} @($review) $false
'Frontend advisory gate passed six cases: exact review, unknown advisory, expiry, version mismatch, incomplete response and unresolved chain.'
exit 0
