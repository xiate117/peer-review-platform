$ErrorActionPreference = "Stop"

$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$launcher = Join-Path $projectRoot "scripts\start-demo.ps1"
$icon = Join-Path $projectRoot "docs\brand\app.ico"
$desktop = [Environment]::GetFolderPath("Desktop")
$nameCodes = @(0x5E08,0x751F,0x5171,0x8BC4,0x4F5C,0x4E1A,0x7BA1,0x7406,0x5E73,0x53F0)
$shortcutName = (-join ($nameCodes | ForEach-Object { [char]$_ })) + ".lnk"
$shortcutPath = Join-Path $desktop $shortcutName

if (-not (Test-Path $launcher)) {
    throw "Launcher not found: $launcher"
}
if (-not (Test-Path $icon)) {
    throw "Icon not found: $icon"
}

$shell = New-Object -ComObject WScript.Shell
$shortcut = $shell.CreateShortcut($shortcutPath)
$shortcut.TargetPath = "$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe"
$shortcut.Arguments = "-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File `"$launcher`""
$shortcut.WorkingDirectory = $projectRoot
$shortcut.IconLocation = "$icon,0"
$shortcut.Description = "Launch the Peer Review demonstration workspace"
$shortcut.Save()

Write-Host "Shortcut created: $shortcutPath"
