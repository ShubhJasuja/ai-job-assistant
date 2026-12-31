$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$id=[Guid]::NewGuid().ToString('N').Substring(0,8)
$net="pathwise-oci-test-$id"
$upstream="pathwise-oci-upstream-$id"
$edge="pathwise-oci-edge-$id"
$caddy='caddy:2-alpine@sha256:eb4d35b7452d1ab6171fbdbe8d9275b2301dad6dad92115d91e19fb9b24d510f'
$config=Join-Path $root 'deployment/Caddyfile.oci'
$previous=$env:PATHWISE_OCI_INGRESS_KEY
$env:PATHWISE_OCI_INGRESS_KEY=[Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
$handler=@'
const http = require('node:http');
http.createServer((req, res) => {
  req.resume();
  req.on('end', () => {
    res.setHeader('Content-Type', 'application/json');
    res.setHeader('Set-Cookie', 'pathwise_refresh=fixture; Path=/api/v1/auth; Secure; HttpOnly; SameSite=Strict');
    res.end(JSON.stringify({
      path: req.url, origin: req.headers.origin,
      ip: req.headers['x-forwarded-for'], key: Boolean(req.headers['x-pathwise-ingress-key']),
      edgeHeader: Boolean(req.headers['x-vercel-forwarded-for']),
    }));
  });
}).listen(80);
'@
try{
    docker network create $net | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot create the owned ingress fixture network.'}
    docker run -d --name $upstream --network $net --network-alias frontend node:24-alpine node -e $handler | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot start the owned ingress fixture upstream.'}
    docker run -d --name $edge --network $net -p 127.0.0.1:18444:443 --tmpfs /data:rw,noexec,nosuid,nodev,size=32m --tmpfs /config:rw,noexec,nosuid,nodev,size=8m -e APP_DOMAIN=localhost -e ACME_EMAIL=fixture@example.test -e PATHWISE_OCI_INGRESS_KEY -v "${config}:/etc/caddy/Caddyfile:ro" $caddy | Out-Null
    if($LASTEXITCODE -ne 0){throw 'Cannot start the OCI ingress fixture.'}
    $url='https://localhost:18444'
    $ready=$false
    $lastStatus='no response'
    for($i=0;$i -lt 20;$i++){
        try{
            $lastStatus=(Invoke-WebRequest "$url/" -SkipCertificateCheck -SkipHttpErrorCheck -TimeoutSec 3).StatusCode
            if($lastStatus -eq 404){$ready=$true;break}
        }catch{$lastStatus=$_.Exception.Message}
        Start-Sleep -Seconds 1
    }
    if(!$ready){docker logs --tail 15 $edge;throw "OCI ingress fixture did not start ($lastStatus)."}
    $api="$url/api/v1/auth/refresh"
    $headers=@{'X-Pathwise-Ingress-Key'=$env:PATHWISE_OCI_INGRESS_KEY;'X-Vercel-Forwarded-For'='2001:db8::1';'X-Forwarded-For'='198.51.100.1';Origin='https://pathwise.example'}
    $allowed=Invoke-WebRequest "${api}?fixture=1" -Headers $headers -Method Post -SkipCertificateCheck -SkipHttpErrorCheck
    $result=$allowed.Content | ConvertFrom-Json
    if($allowed.StatusCode -ne 200 -or $result.path -ne '/api/v1/auth/refresh?fixture=1' -or $result.origin -ne $headers.Origin -or $result.ip -ne '2001:db8::1' -or $result.key -or $result.edgeHeader){throw 'Ingress did not forward the expected path, origin and verified IP while removing private headers.'}
    if(($allowed.Headers['Cache-Control'] -join ',') -notmatch 'no-store' -or ($allowed.Headers['Set-Cookie'] -join ',') -notmatch 'Secure; HttpOnly; SameSite=Strict'){throw 'Ingress lost the session or no-store response headers.'}
    $oversized=Invoke-WebRequest $api -Method Post -Headers $headers -ContentType 'text/plain' -Body ('x' * 2000001) -SkipCertificateCheck -SkipHttpErrorCheck -TimeoutSec 10
    if($oversized.StatusCode -ne 413){throw 'The OCI ingress did not enforce the request-body ceiling.'}
    foreach($path in @('/actuator/health','/api/v1/auth/refresh')){
        if((Invoke-WebRequest "$url$path" -SkipCertificateCheck -SkipHttpErrorCheck).StatusCode -ne 404){throw 'Public access bypassed the OCI ingress contract.'}
    }
    $headers['X-Vercel-Forwarded-For']='198.51.100.1, 198.51.100.2'
    if((Invoke-WebRequest $api -Headers $headers -SkipCertificateCheck -SkipHttpErrorCheck).StatusCode -ne 404){throw 'Ingress accepted an ambiguous client IP.'}
    $headers['X-Vercel-Forwarded-For']='198.51.100.1'
    $headers['X-Pathwise-Ingress-Key']='incorrect'
    if((Invoke-WebRequest $api -Headers $headers -SkipCertificateCheck -SkipHttpErrorCheck).StatusCode -ne 404){throw 'Ingress accepted an invalid shared key.'}
    Write-Output 'OCI ingress fixture passed: allowed proxy, query, origin, sanitized client IP, cookie, no-store, body ceiling and denial paths.'
}finally{
    docker rm -f $edge $upstream 2>$null | Out-Null
    docker network rm $net 2>$null | Out-Null
    $env:PATHWISE_OCI_INGRESS_KEY=$previous
}
