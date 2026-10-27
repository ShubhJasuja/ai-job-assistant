param([string]$OutputPath = "target/pathwise-source.zip")
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$destination = [IO.Path]::GetFullPath((Join-Path $root $OutputPath))
if (Test-Path -LiteralPath $destination) { throw 'Choose a new output path; existing archives are never overwritten.' }
[IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($destination)) | Out-Null
Add-Type -AssemblyName System.IO.Compression
$rootFiles = @('pom.xml','README.md','AGENTS.md','PROJECT_REVIEW.md','RESUME_STUDIO.md','PRODUCTION_READINESS.md','APPLICATION_ASSISTANCE.md','AUTOMATION_IMPLEMENTATION.md','Dockerfile.backend','Dockerfile.frontend','Dockerfile.application-worker','docker-compose.yml','docker-compose.prod.yml','docker-compose.application-worker.yml','nginx.conf','.gitignore','.dockerignore','.env.example')
$files = & git -C $root ls-files --cached --others --exclude-standard
if ($LASTEXITCODE -ne 0) { throw 'Cannot enumerate source files.' }
$stream = [IO.File]::Open($destination,[IO.FileMode]::CreateNew)
$archive = [IO.Compression.ZipArchive]::new($stream,[IO.Compression.ZipArchiveMode]::Create)
try {
    foreach ($relative in ($files | Sort-Object -Unique)) {
        $normalized = $relative.Replace('\','/')
        $allowed = $rootFiles -contains $normalized -or $normalized -match '^(src/|frontend/src/|frontend/e2e/|extension/|scripts/|latex-compiler/|deployment/|\.github/)'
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
