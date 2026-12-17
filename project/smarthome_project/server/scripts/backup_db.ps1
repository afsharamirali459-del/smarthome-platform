# Safe online SQLite backup for SmartHome database
$ErrorActionPreference = "Stop"
$ServerDir = Split-Path -Parent $PSScriptRoot
$BackupDir = Join-Path (Split-Path -Parent $ServerDir) "database\backups"
New-Item -ItemType Directory -Force -Path $BackupDir | Out-Null

$Timestamp = Get-Date -Format "yyyyMMdd_HHmmss"
$SourceDb = Join-Path $ServerDir "smarthome.db"
$DestDb = Join-Path $BackupDir "smarthome_backup_$Timestamp.db"

& "$ServerDir\.venv\Scripts\python.exe" -c @"
import sqlite3
src = sqlite3.connect(r'$SourceDb')
dst = sqlite3.connect(r'$DestDb')
src.backup(dst)
dst.close()
src.close()
print('Backup created:', r'$DestDb')
"@
