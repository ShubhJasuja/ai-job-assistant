param([string]$InventoryPath='target/runtime-dependencies.txt',[string]$OutputPath='target/runtime-advisories.json',[string]$ReviewPath='dependency-advisory-review.json')
$ErrorActionPreference='Stop'
# Generate the inventory using Maven dependency:list with includeScope=runtime.
# Only public package coordinates/versions are sent to OSV; no source or private config.
$packages=@(Get-Content -LiteralPath $InventoryPath | ForEach-Object {if($_ -match '^\s+([^:\s]+):([^:\s]+):jar:(?:[^:\s]+:)?([^:\s]+):(compile|runtime)(?:\s|$)'){[pscustomobject]@{name="$($Matches[1]):$($Matches[2])";version=$Matches[3]}}} | Sort-Object name,version -Unique)
if(!$packages.Count){throw 'No runtime Maven coordinates were found.'}
$findings=@()
for($offset=0;$offset -lt $packages.Count;$offset+=100){
    $batch=@($packages | Select-Object -Skip $offset -First 100)
    $queries=@($batch | ForEach-Object {@{package=@{ecosystem='Maven';name=$_.name};version=$_.version}})
    $reply=Invoke-RestMethod 'https://api.osv.dev/v1/querybatch' -Method Post -ContentType 'application/json' -Body (@{queries=$queries}|ConvertTo-Json -Depth 8) -TimeoutSec 60
    if(@($reply.results).Count -ne $batch.Count){throw 'Incomplete OSV batch response.'}
    for($index=0;$index -lt $batch.Count;$index++){
        if($reply.results[$index].next_page_token){throw 'OSV pagination requires review; do not accept an incomplete scan.'}
        foreach($item in $reply.results[$index].vulns){
            $detail=Invoke-RestMethod "https://api.osv.dev/v1/vulns/$($item.id)" -TimeoutSec 30
            if(!$detail.withdrawn){$findings+=@{package=$batch[$index].name;version=$batch[$index].version;id=$item.id;aliases=@($detail.aliases);summary=$detail.summary;severity=$detail.severity;references=$detail.references}}
        }
    }
}
$reviews=if(Test-Path -LiteralPath $ReviewPath){(Get-Content -Raw -LiteralPath $ReviewPath|ConvertFrom-Json).reviews}else{@()}
$unreviewed=0
foreach($finding in $findings){$review=@($reviews|Where-Object {$_.id -eq $finding.id -and $_.package -eq $finding.package -and $_.version -eq $finding.version -and $_.status -eq 'not_applicable' -and $_.reason -and [DateTime]::ParseExact($_.reviewBy,'yyyy-MM-dd',[Globalization.CultureInfo]::InvariantCulture) -ge [DateTime]::UtcNow.Date});if($review.Count -eq 1){$finding.review=$review[0]}else{$unreviewed++}}
@{checkedAt=[DateTime]::UtcNow.ToString('o');runtimePackages=$packages.Count;findings=$findings;unreviewedFindings=$unreviewed;source='https://api.osv.dev/v1/querybatch';limitations='Known Maven advisories only; excludes container OS packages, source review, secrets and penetration testing. Reviewed matches are retained visibly and are not a zero-CVE claim.'}|ConvertTo-Json -Depth 12 | Set-Content -LiteralPath $OutputPath
Write-Output "OSV checked $($packages.Count) public runtime Maven coordinates: $($findings.Count) active advisory matches, $unreviewed without a current exact-version review. Details: $OutputPath"
if($unreviewed){throw 'Unreviewed runtime advisory matches require review before release.'}
