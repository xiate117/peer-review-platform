$ErrorActionPreference = "Stop"

$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$desktopLauncher = Join-Path $projectRoot "scripts\start-demo.ps1"
$mobileLauncher = Join-Path $projectRoot "scripts\start-mobile-demo.ps1"
$icon = Join-Path $projectRoot "docs\brand\app.ico"
$desktop = [Environment]::GetFolderPath("Desktop")
$nameCodes = @(0x5E08,0x751F,0x5171,0x8BC4,0x4F5C,0x4E1A,0x7BA1,0x7406,0x5E73,0x53F0)
$shortcutName = (-join ($nameCodes | ForEach-Object { [char]$_ })) + ".lnk"
$shortcutPath = Join-Path $desktop $shortcutName
$mobileSuffix = -join (@(0x624B,0x673A,0x7248) | ForEach-Object { [char]$_ })
$mobileShortcutName = (-join ($nameCodes | ForEach-Object { [char]$_ })) + " - " + $mobileSuffix + ".lnk"
$mobileShortcutPath = Join-Path $desktop $mobileShortcutName

if (-not (Test-Path $desktopLauncher)) {
    throw "Launcher not found: $desktopLauncher"
}
if (-not (Test-Path $mobileLauncher)) {
    throw "Mobile launcher not found: $mobileLauncher"
}
if (-not (Test-Path $icon)) {
    throw "Icon not found: $icon"
}

$shell = New-Object -ComObject WScript.Shell
$shortcut = $shell.CreateShortcut($shortcutPath)
$shortcut.TargetPath = "$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe"
$shortcut.Arguments = "-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File `"$desktopLauncher`""
$shortcut.WorkingDirectory = $projectRoot
$shortcut.IconLocation = "$icon,0"
$shortcut.Description = "Launch the Peer Review demonstration workspace"
$shortcut.Save()

$mobileShortcut = $shell.CreateShortcut($mobileShortcutPath)
$mobileShortcut.TargetPath = "$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe"
$mobileShortcut.Arguments = "-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File `"$mobileLauncher`""
$mobileShortcut.WorkingDirectory = $projectRoot
$mobileShortcut.IconLocation = "$icon,0"
$mobileShortcut.Description = "Launch the Peer Review mobile workspace"
$mobileShortcut.Save()

Write-Host "Desktop shortcut created: $shortcutPath"
Write-Host "Mobile shortcut created: $mobileShortcutPath"
