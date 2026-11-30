param(
    [ValidateSet("Desktop", "Mobile")]
    [string]$Mode = "Desktop"
)

$ErrorActionPreference = "Stop"

$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$workspaceRoot = (Resolve-Path (Join-Path $projectRoot "..\..")).Path
$toolsRoot = Join-Path $workspaceRoot "work\tools"
$runtimeRoot = Join-Path $projectRoot ".demo-runtime"
$stdoutLog = Join-Path $runtimeRoot "application.out.log"
$stderrLog = Join-Path $runtimeRoot "application.err.log"
$pidFile = Join-Path $runtimeRoot "application.pid"
$appUrl = "http://localhost:8080"

function Test-DemoHealth {
    try {
        $health = Invoke-RestMethod -Uri "$appUrl/actuator/health" -TimeoutSec 2
        return $health.status -eq "UP"
    }
    catch {
        return $false
    }
}

function Open-DemoBrowser {
    $targetUrl = if ($Mode -eq "Mobile") { "$appUrl/m" } else { $appUrl }
    Start-Process $targetUrl
    Write-Host "Demo is ready: $targetUrl"
    Write-Host "Teacher: teacher1 / 123456"
    Write-Host "Student: student01 / 123456"
    Write-Host "Admin:   admin / admin123"
}

if (Test-DemoHealth) {
    Write-Host "The demo server is already running."
    Open-DemoBrowser
    exit 0
}

$localJdk = Join-Path $toolsRoot "temurin17\jdk-17.0.21.0.2+1\bin\java.exe"
$javaCommand = if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
    Join-Path $env:JAVA_HOME "bin\java.exe"
}
elseif (Test-Path $localJdk) {
    $localJdk
}
else {
    $systemJava = Get-Command java.exe -ErrorAction SilentlyContinue
    if ($systemJava) { $systemJava.Source } else { $null }
}

if (-not $javaCommand) {
    throw "Java 17 was not found. Install JDK 17 or configure JAVA_HOME."
}

$classesPath = Join-Path $projectRoot "target\classes"
$dependencyClasspathFile = Join-Path $toolsRoot "classpath.txt"
if (-not (Test-Path $classesPath)) {
    throw "Compiled classes are missing. Run .\mvnw.cmd -DskipTests compile first."
}
if (-not (Test-Path $dependencyClasspathFile)) {
    throw "Dependency classpath is missing: $dependencyClasspathFile"
}

$dependencyClasspath = (Get-Content -Raw $dependencyClasspathFile).Trim()
$applicationClasspath = "$classesPath;$dependencyClasspath"
$null = New-Item -ItemType Directory -Path $runtimeRoot -Force

if (Test-Path $stdoutLog) { Remove-Item -LiteralPath $stdoutLog -Force }
if (Test-Path $stderrLog) { Remove-Item -LiteralPath $stderrLog -Force }

$process = Start-Process `
    -FilePath $javaCommand `
    -ArgumentList @("-cp", $applicationClasspath, "com.example.peerreview.PeerReviewApplication") `
    -WorkingDirectory $projectRoot `
    -WindowStyle Hidden `
    -RedirectStandardOutput $stdoutLog `
    -RedirectStandardError $stderrLog `
    -PassThru

Set-Content -LiteralPath $pidFile -Value $process.Id -Encoding ASCII

for ($attempt = 1; $attempt -le 45; $attempt++) {
    Start-Sleep -Seconds 1
    if ($process.HasExited) {
        Write-Host "Application exited unexpectedly. Error log:"
        if (Test-Path $stderrLog) { Get-Content $stderrLog -Tail 30 }
        if (Test-Path $stdoutLog) { Get-Content $stdoutLog -Tail 30 }
        exit 1
    }
    if (Test-DemoHealth) {
        Open-DemoBrowser
        exit 0
    }
}

Write-Host "The server did not become ready within 45 seconds."
if (Test-Path $stderrLog) { Get-Content $stderrLog -Tail 30 }
if (Test-Path $stdoutLog) { Get-Content $stdoutLog -Tail 30 }
exit 1
