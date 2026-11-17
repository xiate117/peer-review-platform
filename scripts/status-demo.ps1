$ErrorActionPreference = "Stop"

$appUrl = "http://localhost:8080"

try {
    $health = Invoke-RestMethod -Uri "$appUrl/actuator/health" -TimeoutSec 3
    $listener = Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
    Write-Host "Demo server: $($health.status)"
    Write-Host "URL: $appUrl"
    if ($listener) {
        Write-Host "PID: $($listener.OwningProcess)"
    }
    exit 0
}
catch {
    $listener = Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($listener) {
        Write-Host "Port 8080 is listening, but the application health check failed."
    }
    else {
        Write-Host "Demo server: STOPPED"
    }
    exit 1
}
