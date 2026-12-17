# Register SmartHome Central Server to start automatically on Windows 10 boot
# Run as Administrator in PowerShell.

$ErrorActionPreference = "Stop"
$StartScript = Join-Path $PSScriptRoot "start_server.bat"

$Action = New-ScheduledTaskAction -Execute "cmd.exe" -Argument "/c `"$StartScript`""
$Trigger = New-ScheduledTaskTrigger -AtStartup
$Settings = New-ScheduledTaskSettingsSet `
    -AllowStartIfOnBatteries `
    -DontStopIfGoingOnBatteries `
    -RestartCount 5 `
    -RestartInterval (New-TimeSpan -Minutes 1) `
    -ExecutionTimeLimit (New-TimeSpan -Days 3650)

Register-ScheduledTask `
    -TaskName "SmartHomeCentralServer" `
    -Action $Action `
    -Trigger $Trigger `
    -Settings $Settings `
    -User "SYSTEM" `
    -RunLevel Highest `
    -Force

Write-Host "[OK] Windows Scheduled Task 'SmartHomeCentralServer' registered for automatic startup." -ForegroundColor Green
