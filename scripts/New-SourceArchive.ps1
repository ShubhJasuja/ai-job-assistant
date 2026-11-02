param([string]$OutputPath = "target/pathwise-source.zip")
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$destination = [IO.Path]::GetFullPath((Join-Path $root $OutputPath))
if (Test-Path -LiteralPath $destination) { throw 'Choose a new output path; existing archives are never overwritten.' }
[IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($destination)) | Out-Null
Add-Type -AssemblyName System.IO.Compression
$rootFiles = @('pom.xml','job-sources.registry.json','dependency-advisory-review.json','nginx.conf','.gitignore','.dockerignore','.env.example','Dockerfile.resume-worker','docker-compose.resume-worker.yml','DEPENDENCY_SECURITY.md','PRODUCT_FEEDBACK.md','CONTAINER_SECURITY_REVIEW.md')
$tracked = @(& git -C $root ls-files --cached)
$files = & git -C $root ls-files --cached --others --exclude-standard
if ($LASTEXITCODE -ne 0) { throw 'Cannot enumerate source files.' }
$stream = [IO.File]::Open($destination,[IO.FileMode]::CreateNew)
$archive = [IO.Compression.ZipArchive]::new($stream,[IO.Compression.ZipArchiveMode]::Create)
try {
    foreach ($relative in ($files | Sort-Object -Unique)) {
        $normalized = $relative.Replace('\','/')
        $allowed = $rootFiles -contains $normalized -or $normalized -match '^(src/|frontend/src/|frontend/e2e/|frontend/checks/|extension/|scripts/|latex-compiler/|deployment/|\.github/)' -or ($tracked -contains $normalized -and $normalized -match '^[^/]+\.md$|^Dockerfile\.[a-z-]+$|^docker-compose(?:\.[a-z-]+)?\.yml$')
        $allowed = $allowed -or ($tracked -contains $normalized -and $normalized.StartsWith('frontend/public/'))
        $allowed = $allowed -or $normalized -match '^frontend/(package(-lock)?\.json|tsconfig[^/]*\.json|vite\.config\.ts|playwright\.config\.ts|index\.html|\.eslintrc\.cjs)$'
        if (!$allowed) { continue }
        if ($normalized -ne '.env.example' -and $normalized -match '(^|/)(\.env[^/]*|node_modules|target|dist|\.git)(/|$)|\.(dump|backup|zip|log|pem|key)$') { continue }
        if ($normalized.EndsWith('.sql') -and !$normalized.StartsWith('src/main/resources/db/migration/')) { continue }
        $path = Join-Path $root $relative
        if (!(Test-Path -LiteralPath $path -PathType Leaf)) { continue }
        $entry = $archive.CreateEntry($normalized)
        $inputFile = [IO.File]::OpenRead($path); $outputFile = $entry.Open()
        try { $inputFile.CopyTo($outputFile) } finally { $inputFile.Dispose(); $outputFile.Dispose() }
    }
} finally { $archive.Dispose(); $stream.Dispose() }
Write-Output "Created source-only archive: $destination"
