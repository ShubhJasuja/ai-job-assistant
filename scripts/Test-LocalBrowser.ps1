param(
    [string]$BackendImage='pathwise-backend:audit',
    [string]$FrontendImage='pathwise-frontend:audit',
    [string]$PdfWorkerImage='',
    [string]$TestPattern=''
)

$ErrorActionPreference='Stop'
& (Join-Path $PSScriptRoot 'Test-ProductionContainers.ps1') -BackendImage $BackendImage -FrontendImage $FrontendImage -PdfWorkerImage $PdfWorkerImage -BrowserOnly -TestPattern $TestPattern
