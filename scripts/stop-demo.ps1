$ErrorActionPreference = "Stop"

$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$pidFile = Join-Path $projectRoot ".demo-runtime\application.pid"

function Stop-VerifiedProcess([int]$processId, [datetime]$expectedStart) {
    $process = Get-Process -Id $processId -ErrorAction SilentlyContinue
    if (-not $process -or $process.ProcessName -ne "java") {
        return $false
    }
    if ($process.StartTime -lt $expectedStart.AddMinutes(-2)) {
        return $false
    }
    $processInfo = Get-CimInstance Win32_Process -Filter "ProcessId = $processId" -ErrorAction SilentlyContinue
    if ($processInfo -and $processInfo.CommandLine -notmatch "com\.example\.peerreview\.PeerReviewApplication") {
        throw "PID $processId is not the configured demo process. It was not stopped."
    }
    Stop-Process -Id $processId
    return $true
}

if (Test-Path $pidFile) {
    $processId = [int](Get-Content -Raw $pidFile).Trim()
    $expectedStart = (Get-Item $pidFile).LastWriteTime
    if (Stop-VerifiedProcess $processId $expectedStart) {
        Remove-Item -LiteralPath $pidFile -Force
        Write-Host "Demo server stopped."
        exit 0
    }
    Remove-Item -LiteralPath $pidFile -Force
}

$listener = Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
if ($listener) {
    $expectedStart = (Get-Date).AddHours(-12)
    if (Stop-VerifiedProcess $listener.OwningProcess $expectedStart) {
        Write-Host "Demo server stopped."
        exit 0
    }
}

Write-Host "No running demo server was found."
