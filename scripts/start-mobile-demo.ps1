$ErrorActionPreference = "Stop"

$launcher = Join-Path $PSScriptRoot "start-demo.ps1"
& $launcher -Mode Mobile
exit $LASTEXITCODE
