@echo off
setlocal
cd /d "%~dp0\.."
if not exist "..\logs" mkdir "..\logs"
echo [%date% %time%] Starting SmartHome Central Server... >> "..\logs\server.log"
".venv\Scripts\uvicorn.exe" main:app --host 0.0.0.0 --port 8000 --log-level info >> "..\logs\server.log" 2>&1
