@echo off
setlocal
cd /d "%~dp0.."
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0Collect-Cau2-Evidence.ps1" %*
exit /b %errorlevel%
