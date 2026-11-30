@echo off
setlocal
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0start-mobile-demo.ps1"
endlocal
if errorlevel 1 pause
