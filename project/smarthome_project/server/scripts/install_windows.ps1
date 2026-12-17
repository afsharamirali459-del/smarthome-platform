# SmartHome Central Server - Windows 10 Installation Script (Dell Precision 5540)
# Run in PowerShell as Administrator from the server/ directory.

$ErrorActionPreference = "Stop"
$ServerDir = Split-Path -Parent $PSScriptRoot
Set-Location $ServerDir

Write-Host "=== SmartHome Central Server Windows 10 Installer ===" -ForegroundColor Cyan

# 1. Verify Python 3.12
python --version

# 2. Create virtual environment and install dependencies
if (-not (Test-Path "$ServerDir\.venv")) {
    Write-Host "Creating Python virtual environment..."
    python -m venv "$ServerDir\.venv"
}
& "$ServerDir\.venv\Scripts\python.exe" -m pip install --upgrade pip
& "$ServerDir\.venv\Scripts\pip.exe" install -r "$ServerDir\requirements.txt"

# 3. Create logs and backups folders
New-Item -ItemType Directory -Force -Path "$ServerDir\..\logs" | Out-Null
New-Item -ItemType Directory -Force -Path "$ServerDir\..\database\backups" | Out-Null

# 4. Prepare .env with strong generated JWT secret if missing
if (-not (Test-Path "$ServerDir\.env")) {
    Copy-Item "$ServerDir\.env.example" "$ServerDir\.env"
    $jwtSecret = & "$ServerDir\.venv\Scripts\python.exe" -c "import secrets; print(secrets.token_urlsafe(48))"
    (Get-Content "$ServerDir\.env") -replace '^SMARTHOME_JWT_SECRET=.*', "SMARTHOME_JWT_SECRET=$jwtSecret" |
        Set-Content "$ServerDir\.env" -Encoding UTF8
    Write-Host "[OK] Created server/.env with freshly generated JWT secret." -ForegroundColor Green
    Write-Host "[ACTION] Set SMARTHOME_INITIAL_ADMIN_PASSWORD in server/.env or enter it at the prompt below." -ForegroundColor Yellow
}

# 5. Initialize SQLite Database
& "$ServerDir\.venv\Scripts\python.exe" "$ServerDir\init_db.py"

# 6. Disable automatic sleep while plugged into AC power (Dell Precision 5540 continuous operation)
Write-Host "Configuring Windows power profile: disable sleep & hibernation on AC power..."
powercfg /change standby-timeout-ac 0
powercfg /change hibernate-timeout-ac 0
powercfg /change disk-timeout-ac 0

# 7. Configure Windows Defender Firewall for Private LAN + Tailscale ONLY (never Public profile)
Write-Host "Adding Windows Firewall rules for Private network profile (ports 8000 and 1883)..."
New-NetFirewallRule -DisplayName "SmartHome FastAPI (Private LAN/Tailscale)" `
    -Direction Inbound -Protocol TCP -LocalPort 8000 -Profile Private -Action Allow -ErrorAction SilentlyContinue | Out-Null
New-NetFirewallRule -DisplayName "SmartHome Mosquitto MQTT (Private LAN)" `
    -Direction Inbound -Protocol TCP -LocalPort 1883 -Profile Private -Action Allow -ErrorAction SilentlyContinue | Out-Null

Write-Host "=== Installation Complete ===" -ForegroundColor Green
Write-Host "Next steps:"
Write-Host "1. Install Eclipse Mosquitto and create MQTT user: mosquitto_passwd -c C:\SmartHome\server\mosquitto\passwd.txt esp32"
Write-Host "2. Reserve a static LAN IP for this laptop in your home router DHCP settings."
Write-Host "3. Install Tailscale on Windows 10 and Android for encrypted remote access."
Write-Host "4. Run scripts\register_autostart.ps1 to enable automatic startup with Windows."
