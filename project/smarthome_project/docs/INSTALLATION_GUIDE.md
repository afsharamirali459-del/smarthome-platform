# SmartHome Installation & Operations Guide

## 1. Architecture Summary
- **Android Client (`app/`)**: Native Kotlin + Jetpack Compose + Material 3 + Room + Retrofit/OkHttp WebSockets + Direct ESP32 Bluetooth (Classic SPP / BLE). Full Persian RTL industrial dashboard.
- **Central Laptop Server (`server/`)**: Dell Precision 5540 (Windows 10) running Python 3.12 + FastAPI + Uvicorn + SQLite/SQLAlchemy + Eclipse Mosquitto MQTT.
- **Hardware Controller (`firmware/`)**: ESP32 DevKit (`ESP-WROOM-32`). Existing firmware and GPIO assignments are preserved; see `docs/MQTT_BLUETOOTH_ESP32.md`.

## 2. Windows 10 Security Advisory (Important)
Windows 10 reached standard End of Support in October 2025 (unless enrolled in Extended Security Updates). **Never expose this laptop directly to the public internet via router port forwarding.**
- Keep ports `8000` (FastAPI) and `1883` (Mosquitto) restricted to the **Private LAN** and **Tailscale encrypted mesh network** only.
- Keep Windows Defender active and apply any available ESU/security patches, or consider upgrading the host OS to Windows 11 / Linux when feasible for permanent 24/7 operation.

## 3. Laptop Server Installation (Windows 10)
1. Install **Python 3.12** (check "Add Python to PATH").
2. Install **Eclipse Mosquitto** (Windows x64 installer) and configure `server/mosquitto/mosquitto_smarthome.conf`.
   - Create MQTT credentials:
     ```powershell
     "C:\Program Files\mosquitto\mosquitto_passwd.exe" -c C:\SmartHome\server\mosquitto\passwd.txt smarthome_esp32
     ```
3. Configure **Router DHCP Reservation** for the Dell Precision 5540 MAC address (e.g., `192.168.1.100`).
4. Copy `server/.env.example` to `server/.env` and set:
   - `SMARTHOME_INITIAL_ADMIN_PASSWORD=2580` (used ONLY once during `init_db.py`; stored hashed with scrypt, and forced to change on first login — remove the line from `.env` afterward).
   - `SMARTHOME_MQTT_USERNAME` and `SMARTHOME_MQTT_PASSWORD`.
5. Run PowerShell as Administrator:
   ```powershell
   cd server\scripts
   .\install_windows.ps1
   .\register_autostart.ps1
   ```
6. Start the server immediately with `server\scripts\start_server.bat` or `Start-ScheduledTask -TaskName SmartHomeCentralServer`.

## 4. Private Remote Access via Tailscale
1. Install **Tailscale** on the Dell Precision 5540 Windows 10 laptop and sign in.
2. Install **Tailscale** on your Android smartphone with the same tailnet account.
3. Note the laptop's Tailscale IP (`100.x.y.z`) or MagicDNS hostname.
4. In the Android SmartHome app -> **اتصال سرور (Server Connection)** -> enter the Tailscale IP and port `8000`, switch mode to **دسترسی راه دور (Tailscale)**, and tap **تست سلامت**.

## 5. Database Backup & Restore
- **Backup**: `.\server\scripts\backup_db.ps1` (creates a consistent online snapshot in `database\backups\`).
- **Restore**: `.\server\scripts\restore_db.ps1 -BackupFile ..\database\backups\smarthome_backup_YYYYMMDD_HHMMSS.db`.
- **PostgreSQL Migration Path**: Set `SMARTHOME_DATABASE_URL=postgresql+psycopg://user:pass@host:5432/smarthome` in `server/.env` without rewriting application code.

## 6. Android APK Generation
```bash
./gradlew :app:assembleDebug
# Output APK: app/build/outputs/apk/debug/app-debug.apk
```
For a signed release build, use AI Studio's APK/AAB export menu or `./gradlew :app:assembleRelease`.
