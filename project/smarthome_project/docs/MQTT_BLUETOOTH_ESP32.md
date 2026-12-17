# MQTT Topics, Direct Bluetooth Protocol & ESP32 Compatibility Guide

## 1. MQTT Topic Architecture (ESP32 <-> Laptop Mosquitto Broker)
All payloads are UTF-8 JSON. Topics are configurable in `server/.env`:

| Purpose | Default Topic | Direction |
|---|---|---|
| Sensor telemetry | `smarthome/esp32/sensors` | ESP32 -> Server |
| Device states | `smarthome/esp32/devices/status` | ESP32 -> Server |
| Device commands | `smarthome/esp32/devices/commands` | Server -> ESP32 |
| Command ACK | `smarthome/esp32/devices/ack` | ESP32 -> Server |
| System health / LWT | `smarthome/esp32/system/status` | ESP32 -> Server |

### Sensor Payload Example (`smarthome/esp32/sensors`)
```json
{
  "mq9_digital": 1,
  "flame_digital": 1,
  "w1209_active": true,
  "w1209_temp_c": null,
  "w1209_high_temp": false,
  "w1209_status_text": "Active"
}
```
*Hardware polarity rules enforced end-to-end:*
- `mq9_digital`: `0` = Gas Danger, `1` = Normal.
- `flame_digital`: `0` = Flame Detected, `1` = No Flame.
- `w1209_temp_c`: Must be `null` if ESP32 does not measure temperature; the server and Android app never fabricate temperatures.

### Command & ACK Example
Command (`smarthome/esp32/devices/commands`):
```json
{"request_id":"a1b2c3d4","device_id":"main_door_servo","command":"OPEN","require_ack":true}
```
Acknowledgement (`smarthome/esp32/devices/ack`):
```json
{"request_id":"a1b2c3d4","device_id":"main_door_servo","status":"confirmed","state":"OPEN","message":"Servo moved to open angle"}
```

## 2. Direct ESP32 Bluetooth Protocol (No Internet / Local Fallback)
- Uses the ESP-WROOM-32 built-in Bluetooth (no external HC-05 module assumed).
- Single active mode selected in Android (`CLASSIC_SPP` using standard SPP UUID `00001101-0000-1000-8000-00805F9B34FB` OR `BLE_GATT` with configurable Service/TX/RX UUIDs).
- Newline-delimited JSON (`\n`) frames:
  - ESP32 -> Android: `{"type":"sensors","mq9_digital":1,"flame_digital":1,"w1209_active":true,"w1209_temp":null}`
  - Android -> ESP32: `{"type":"command","device_id":"main_light","command":"ON","request_id":"9f21"}`
  - ESP32 -> Android: `{"type":"ack","device_id":"main_light","status":"confirmed","state":"ON","request_id":"9f21"}`

## 3. Existing ESP32 Firmware Compatibility (Section 18 — Pending Your Code)
Before activating `SMARTHOME_ESP32_FIRMWARE_VERIFIED=true`, provide your complete existing ESP32 sketch so we can inspect and preserve:
1. Exact GPIO pin assignments for MQ-9, Flame/Light, W1209, 3 lighting circuits, SG90 servo, roller shutter motor, water pump, and LCD.
2. Existing Bluetooth mode (BluetoothSerial Classic SPP vs BLE) and current serial command tokens.
3. Existing Wi-Fi connection logic and LCD update routines.
4. Map those exact commands inside `server/esp32_adapter.py` with minimal, non-destructive additions to the ESP32 sketch.
