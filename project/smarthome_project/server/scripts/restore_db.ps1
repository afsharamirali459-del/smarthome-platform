# Restore SmartHome SQLite database from a backup file
param(
    [Parameter(Mandatory=$true)]
    [string]$BackupFile
)

$ErrorActionPreference = "Stop"
$ServerDir = Split-Path -Parent $PSScriptRoot
$TargetDb = Join-Path $ServerDir "smarthome.db"

if (-not (Test-Path $BackupFile)) {
    throw "Backup file not found: $BackupFile"
}

Write-Host "Stopping SmartHomeCentralServer task if running..."
Stop-ScheduledTask -TaskName "SmartHomeCentralServer" -ErrorAction SilentlyContinue

Copy-Item -Path $BackupFile -Destination $TargetDb -Force
Write-Host "[OK] Restored $TargetDb from $BackupFile" -ForegroundColor Green
Write-Host "Restarting SmartHomeCentralServer..."
Start-ScheduledTask -TaskName "SmartHomeCentralServer" -ErrorAction SilentlyContinue
