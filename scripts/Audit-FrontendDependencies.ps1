param([string]$AuditPath='', [string]$OutputPath='target/frontend-advisories.json', [string]$ReviewPath='dependency-advisory-review.json')
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$lock=Get-Content -Raw (Join-Path $root 'frontend/package-lock.json') | ConvertFrom-Json -AsHashtable
if($AuditPath){$report=Get-Content -Raw -LiteralPath $AuditPath | ConvertFrom-Json}
else {
    Push-Location (Join-Path $root 'frontend')
    try {$raw=& npm audit --json --fetch-retries=0 --fetch-timeout=20000; $auditExit=$LASTEXITCODE} finally {Pop-Location}
    if($auditExit -notin @(0,1)){throw 'npm audit failed; no clean scan is available.'}
    $report=($raw -join "`n") | ConvertFrom-Json
}
if($report.error -or !$report.metadata -or $null -eq $report.vulnerabilities){throw 'Incomplete npm audit response; do not treat it as a clean scan.'}
$reviews=(Get-Content -Raw -LiteralPath $ReviewPath | ConvertFrom-Json).reviews
$unreviewed=0;$sources=0
foreach($package in $report.vulnerabilities.PSObject.Properties){
    if(!@($package.Value.via).Count){throw 'An advisory chain has no source.'}
    foreach($via in $package.Value.via){
        if($via -is [string]){if(!$report.vulnerabilities.PSObject.Properties[$via]){throw 'An advisory chain could not be resolved.'};continue}
        $sources++
        if(!@($package.Value.nodes).Count){throw 'An advisory has no resolved package locations.'}
        foreach($node in $package.Value.nodes){
            $version=$lock.packages[$node].version
            if(!$version){throw 'The audit does not match the current lockfile.'}
            $matching=@($reviews | Where-Object {
                $_.ecosystem -eq 'npm' -and $_.package -eq $package.Name -and $_.version -eq $version -and
                $_.source -eq $via.url -and $_.status -eq 'not_applicable' -and $_.reason -and
                [DateTime]::ParseExact($_.reviewBy,'yyyy-MM-dd',[Globalization.CultureInfo]::InvariantCulture) -ge [DateTime]::UtcNow.Date
            })
            if($matching.Count -ne 1){$unreviewed++}
        }
    }
}
if($report.vulnerabilities.PSObject.Properties.Count -and !$sources){throw 'No underlying advisory was resolved.'}
$destination=Join-Path $root $OutputPath
[IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($destination)) | Out-Null
@{checkedAt=[DateTime]::UtcNow.ToString('o');audit=$report;reviews=@($reviews|Where-Object {$_.ecosystem -eq 'npm'});unreviewedFindings=$unreviewed}|ConvertTo-Json -Depth 40|Set-Content -LiteralPath $destination
Write-Output "npm audit retains $($report.metadata.vulnerabilities.total) package findings; $unreviewed lack a current exact-version review. Full result: $OutputPath"
if($unreviewed){throw 'Unreviewed npm advisory matches require review before release.'}
exit 0
