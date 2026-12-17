# SmartHome REST API & WebSocket Contract

Both the Android application (`app/src/main/java/com/example/data/network/`) and the Python FastAPI server (`server/main.py`) strictly adhere to this contract.

## Authentication
All protected endpoints require header:
`Authorization: Bearer <jwt_access_token>`

If `user.must_change_password == true`, the server returns HTTP `403` on all endpoints except `/api/v1/auth/change-password`, `/api/v1/auth/me`, and `/api/v1/auth/logout`.

| Method | Path | Role | Description |
|---|---|---|---|
| `POST` | `/api/v1/auth/login` | Public (rate-limited) | Authenticate with `username`, `password`. Returns JWT + user profile + permissions. |
| `POST` | `/api/v1/auth/change-password` | Authenticated | Update password (min 8 chars); clears `must_change_password`. |
| `POST` | `/api/v1/auth/logout` | Authenticated | Revokes current JWT session `jti` in SQLite `sessions`. |
| `GET` | `/api/v1/auth/me` | Authenticated | Returns current user & permissions. |
| `GET` | `/api/v1/users` | Admin | List all user accounts and permissions. |
| `POST` | `/api/v1/users` | Admin | Create user with role (`admin`, `standard`, `viewer`) and custom device allowlist. |
| `PUT` | `/api/v1/users/{user_id}` | Admin | Edit username, password, role, active state, and permissions. |
| `DELETE` | `/api/v1/users/{user_id}` | Admin | Delete non-primary user account. |
| `GET` | `/api/v1/sensors` | Authenticated | Latest snapshot for MQ-9, Flame/Light, and W1209 Thermostat. |
| `PATCH` | `/api/v1/sensors/{sensor_id}/monitoring` | Admin / Alarm Mgr | Enable or disable software alarm monitoring (`{"monitoring_active": bool}`). |
| `GET` | `/api/v1/devices` | Authenticated | Status of all 7 hardware devices including LCD lines & firmware verification flag. |
| `POST` | `/api/v1/devices/{device_id}/command` | Authorized | Dispatch command (`{"command":"ON","request_id":"..."}`). Enforces server-side RBAC and ACK workflow. |
| `GET` | `/api/v1/alarms` | Authenticated | Chronological alarm history (up to 200 recent events). |
| `POST` | `/api/v1/alarms/{alarm_id}/acknowledge` | Admin / Standard | Marks an alarm acknowledged with username and timestamp. |
| `GET` | `/api/v1/system/health` | Public | Server, MQTT broker, ESP32 heartbeat, and client count health check. |
| `GET` | `/api/v1/audit/logs` | Admin | Recent security & command audit log entries. |

## Real-Time WebSocket (`/ws/realtime`)
- Connect with header `Authorization: Bearer <jwt_access_token>`.
- Client sends periodic heartbeat: `{"type":"ping","ts":1730000000000}` -> Server replies `{"type":"pong","ts":1730000000000}`.
- Server pushes JSON envelopes:
  - `{"type":"telemetry","sensors":{...},"devices":[...],"health":{...}}`
  - `{"type":"device_ack","payload":{"request_id":"...","device_id":"...","status":"confirmed","message":"...","current_state":"ON"}}`
  - `{"type":"alarm","payload":{"id":"...","alarm_type":"gas_danger","sensor_name":"...","timestamp_ms":...,"is_active":true,...}}`
  - `{"type":"system_health","payload":{...}}`
- Android client automatically reconnects using bounded exponential backoff (1s -> 2s -> 4s -> 8s -> 15s) and flags stale telemetry if no fresh update arrives within the configured threshold (default 5s).
