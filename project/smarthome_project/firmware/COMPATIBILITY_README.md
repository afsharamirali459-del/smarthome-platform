# ESP32 Firmware Compatibility Directory

Per project requirements (Section 18), your existing ESP32 SmartHome firmware has **NOT** been rewritten or replaced with guessed GPIO assignments or fabricated hardware commands.

Place your current ESP32 source file (`.ino` or PlatformIO `src/main.cpp`) here or share it in chat so we can:
1. Audit every GPIO assignment and existing hardware routine without breaking anything.
2. Confirm whether your firmware uses built-in Bluetooth Classic (`BluetoothSerial`) or BLE (`BLEDevice`).
3. Update `server/esp32_adapter.py` and add a thin, non-destructive MQTT + JSON ACK bridge to your existing sketch.
