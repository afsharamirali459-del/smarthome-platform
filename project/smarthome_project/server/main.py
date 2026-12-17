"""SmartHome Central Laptop Server — FastAPI REST API + WebSocket + MQTT + RBAC."""

from __future__ import annotations

import asyncio
import json
import logging
import uuid
from contextlib import asynccontextmanager
from datetime import datetime, timezone
from typing import Any

from fastapi import Depends, FastAPI, HTTPException, Request, WebSocket, WebSocketDisconnect, status
from fastapi.middleware.cors import CORSMiddleware
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from pydantic import BaseModel, Field
from sqlalchemy.orm import Session

from config import get_settings
from database import (
    AlarmHistoryModel,
    AuditLogModel,
    Base,
    DeviceHistoryModel,
    DeviceModel,
    PermissionModel,
    SensorModel,
    SessionModel,
    UserModel,
    engine,
    get_db,
    utc_now,
    utc_now_ms,
)
from mqtt_bridge import MqttBridge, RealtimeHub
from security import (
    SlidingWindowRateLimiter,
    create_access_token,
    decode_access_token,
    hash_password,
    verify_password,
)

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s: %(message)s",
)
logger = logging.getLogger("smarthome.api")

settings = get_settings()
realtime_hub = RealtimeHub()
mqtt_bridge = MqttBridge(realtime_hub)
login_rate_limiter = SlidingWindowRateLimiter(max_attempts=8, window_seconds=60)
bearer_scheme = HTTPBearer(auto_error=False)


@asynccontextmanager
async def lifespan(_: FastAPI):
    Base.metadata.create_all(bind=engine)
    loop = asyncio.get_running_loop()
    mqtt_bridge.start(loop)
    yield
    mqtt_bridge.stop()


app = FastAPI(
    title=settings.app_name,
    version=settings.server_version,
    lifespan=lifespan,
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.parsed_cors_origins,
    allow_credentials=False,
    allow_methods=["GET", "POST", "PUT", "PATCH", "DELETE"],
    allow_headers=["Authorization", "Content-Type", "Accept"],
)


# --- Pydantic Schemas ---


class PermissionsSchema(BaseModel):
    allowed_device_ids: list[str] = Field(default_factory=list)
    can_acknowledge_alarms: bool = False
    can_manage_alarm_settings: bool = False
    can_manage_users: bool = False
    can_manage_config: bool = False


class LoginRequest(BaseModel):
    username: str = Field(min_length=1, max_length=64)
    password: str = Field(min_length=1, max_length=128)


class ChangePasswordRequest(BaseModel):
    current_password: str = Field(min_length=1, max_length=128)
    new_password: str = Field(min_length=8, max_length=128)


class CreateUserRequest(BaseModel):
    username: str = Field(min_length=2, max_length=64)
    password: str = Field(min_length=8, max_length=128)
    role: str = Field(pattern="^(admin|standard|viewer)$")
    is_active: bool = True
    permissions: PermissionsSchema


class UpdateUserRequest(BaseModel):
    username: str | None = Field(default=None, min_length=2, max_length=64)
    password: str | None = Field(default=None, min_length=8, max_length=128)
    role: str | None = Field(default=None, pattern="^(admin|standard|viewer)$")
    is_active: bool | None = None
    permissions: PermissionsSchema | None = None


class DeviceCommandRequest(BaseModel):
    command: str = Field(min_length=1, max_length=32)
    request_id: str = Field(min_length=1, max_length=64)


class SensorMonitoringUpdateRequest(BaseModel):
    monitoring_active: bool


# --- Helpers & Auth Dependencies ---


def serialize_user(user: UserModel) -> dict[str, Any]:
    perm = user.permission
    allowed = json.loads(perm.allowed_device_ids_json) if perm else []
    return {
        "id": user.id,
        "username": user.username,
        "role": user.role_name,
        "is_active": user.is_active,
        "must_change_password": user.must_change_password,
        "permissions": {
            "allowed_device_ids": allowed,
            "can_acknowledge_alarms": perm.can_acknowledge_alarms if perm else False,
            "can_manage_alarm_settings": perm.can_manage_alarm_settings if perm else False,
            "can_manage_users": perm.can_manage_users if perm else False,
            "can_manage_config": perm.can_manage_config if perm else False,
        },
        "last_login_at": user.last_login_at.isoformat() if user.last_login_at else None,
        "created_at": user.created_at.isoformat() if user.created_at else None,
    }


def write_audit(db: Session, username: str, action: str, target: str, success: bool = True) -> None:
    db.add(
        AuditLogModel(
            id=str(uuid.uuid4()),
            username=username,
            action=action,
            target=target,
            timestamp_ms=utc_now_ms(),
            success=success,
        )
    )
    db.commit()


def _resolve_authenticated_user(token: str, db: Session) -> tuple[UserModel, SessionModel]:
    payload = decode_access_token(token)
    if not payload:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Invalid or expired token")
    jti = payload.get("jti")
    user_id = int(payload.get("sub", 0))
    session = db.get(SessionModel, jti)
    if not session or session.revoked:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Session revoked or expired")
    expires_at = session.expires_at
    if expires_at.tzinfo is None:
        expires_at = expires_at.replace(tzinfo=timezone.utc)
    if expires_at < utc_now():
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Session expired")
    user = db.get(UserModel, user_id)
    if not user or not user.is_active:
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="User account disabled")
    return user, session


def get_current_user_allow_pw_change(
    creds: HTTPAuthorizationCredentials | None = Depends(bearer_scheme),
    db: Session = Depends(get_db),
) -> tuple[UserModel, SessionModel]:
    if not creds or not creds.credentials:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Missing bearer token")
    return _resolve_authenticated_user(creds.credentials, db)


def get_current_user(
    auth: tuple[UserModel, SessionModel] = Depends(get_current_user_allow_pw_change),
) -> UserModel:
    user, _ = auth
    if user.must_change_password:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Initial password change required before accessing SmartHome API",
        )
    return user


def require_admin(user: UserModel = Depends(get_current_user)) -> UserModel:
    if user.role_name != "admin":
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Administrator role required")
    return user


# --- Auth Endpoints ---


@app.post("/api/v1/auth/login")
def login(body: LoginRequest, request: Request, db: Session = Depends(get_db)):
    client_ip = request.client.host if request.client else "unknown"
    rate_key = f"{client_ip}:{body.username.lower()}"
    if not login_rate_limiter.check_and_record(rate_key):
        raise HTTPException(status_code=status.HTTP_429_TOO_MANY_REQUESTS, detail="Too many login attempts")

    user = db.query(UserModel).filter(UserModel.username == body.username.strip()).first()
    if not user or not verify_password(body.password, user.password_hash):
        write_audit(db, body.username.strip(), "login_failed", client_ip, success=False)
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Invalid credentials")

    if not user.is_active:
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Account disabled")

    login_rate_limiter.reset(rate_key)
    token, jti, expires_at = create_access_token(user.id, user.username, user.role_name)
    user.last_login_at = utc_now()
    db.add(
        SessionModel(
            jti=jti,
            user_id=user.id,
            expires_at=expires_at,
            revoked=False,
            client_ip=client_ip,
        )
    )
    db.commit()
    write_audit(db, user.username, "login_success", client_ip, success=True)

    return {
        "access_token": token,
        "token_type": "bearer",
        "expires_in": settings.jwt_expire_minutes * 60,
        "user": serialize_user(user),
    }


@app.post("/api/v1/auth/change-password")
def change_password(
    body: ChangePasswordRequest,
    auth: tuple[UserModel, SessionModel] = Depends(get_current_user_allow_pw_change),
    db: Session = Depends(get_db),
):
    user, _ = auth
    if not verify_password(body.current_password, user.password_hash):
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="Current password is incorrect")
    if body.new_password == body.current_password:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="New password must differ from current")
    user.password_hash = hash_password(body.new_password)
    user.must_change_password = False
    db.commit()
    write_audit(db, user.username, "password_changed", user.username, success=True)
    return {"status": "ok", "message": "Password updated successfully"}


@app.post("/api/v1/auth/logout")
def logout(
    auth: tuple[UserModel, SessionModel] = Depends(get_current_user_allow_pw_change),
    db: Session = Depends(get_db),
):
    user, session = auth
    session.revoked = True
    db.commit()
    write_audit(db, user.username, "logout", session.jti, success=True)
    return {"status": "ok", "message": "Logged out"}


@app.get("/api/v1/auth/me")
def get_me(auth: tuple[UserModel, SessionModel] = Depends(get_current_user_allow_pw_change)):
    user, _ = auth
    return serialize_user(user)


# --- Admin User Management Endpoints ---


@app.get("/api/v1/users")
def list_users(_: UserModel = Depends(require_admin), db: Session = Depends(get_db)):
    return [serialize_user(u) for u in db.query(UserModel).order_by(UserModel.id.asc()).all()]


@app.post("/api/v1/users", status_code=status.HTTP_201_CREATED)
def create_user(
    body: CreateUserRequest,
    admin: UserModel = Depends(require_admin),
    db: Session = Depends(get_db),
):
    if db.query(UserModel).filter(UserModel.username == body.username.strip()).first():
        raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="Username already exists")

    user = UserModel(
        username=body.username.strip(),
        password_hash=hash_password(body.password),
        role_name=body.role,
        is_active=body.is_active,
        must_change_password=False,
    )
    db.add(user)
    db.flush()
    db.add(
        PermissionModel(
            user_id=user.id,
            allowed_device_ids_json=json.dumps(
                [] if body.role == "viewer" else body.permissions.allowed_device_ids
            ),
            can_acknowledge_alarms=body.permissions.can_acknowledge_alarms,
            can_manage_alarm_settings=body.permissions.can_manage_alarm_settings or body.role == "admin",
            can_manage_users=body.role == "admin",
            can_manage_config=body.role == "admin",
        )
    )
    db.commit()
    db.refresh(user)
    write_audit(db, admin.username, "create_user", user.username, success=True)
    return serialize_user(user)


@app.put("/api/v1/users/{user_id}")
def update_user(
    user_id: int,
    body: UpdateUserRequest,
    admin: UserModel = Depends(require_admin),
    db: Session = Depends(get_db),
):
    user = db.get(UserModel, user_id)
    if not user:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="User not found")
    if body.username:
        cleaned = body.username.strip()
        dup = db.query(UserModel).filter(UserModel.username == cleaned, UserModel.id != user_id).first()
        if dup:
            raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="Username already exists")
        user.username = cleaned
    if body.password:
        user.password_hash = hash_password(body.password)
    if body.role:
        user.role_name = body.role
    if body.is_active is not None:
        if user.username == "admin" and not body.is_active:
            raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="Cannot disable primary admin")
        user.is_active = body.is_active
    if body.permissions and user.permission:
        user.permission.allowed_device_ids_json = json.dumps(
            [] if user.role_name == "viewer" else body.permissions.allowed_device_ids
        )
        user.permission.can_acknowledge_alarms = body.permissions.can_acknowledge_alarms
        user.permission.can_manage_alarm_settings = body.permissions.can_manage_alarm_settings
        user.permission.can_manage_users = user.role_name == "admin"
        user.permission.can_manage_config = user.role_name == "admin"

    db.commit()
    db.refresh(user)
    write_audit(db, admin.username, "update_user", user.username, success=True)
    return serialize_user(user)


@app.delete("/api/v1/users/{user_id}")
def delete_user(
    user_id: int,
    admin: UserModel = Depends(require_admin),
    db: Session = Depends(get_db),
):
    user = db.get(UserModel, user_id)
    if not user:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="User not found")
    if user.username == "admin":
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="Cannot delete primary admin")
    username = user.username
    db.delete(user)
    db.commit()
    write_audit(db, admin.username, "delete_user", username, success=True)
    return {"status": "ok", "message": "User deleted"}


# --- Sensors, Devices, Alarms, Health & Audit ---


@app.get("/api/v1/sensors")
def get_sensors(_: UserModel = Depends(get_current_user), db: Session = Depends(get_db)):
    return mqtt_bridge._sensors_snapshot_dict(db, utc_now_ms())


@app.patch("/api/v1/sensors/{sensor_id}/monitoring")
def update_sensor_monitoring(
    sensor_id: str,
    body: SensorMonitoringUpdateRequest,
    user: UserModel = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    if user.role_name != "admin" and not (user.permission and user.permission.can_manage_alarm_settings):
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Not authorized to modify safety monitoring")
    sensor = db.get(SensorModel, sensor_id)
    if not sensor:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Sensor not found")
    sensor.monitoring_active = body.monitoring_active
    sensor.updated_at_ms = utc_now_ms()
    db.commit()
    write_audit(
        db,
        user.username,
        f"sensor_monitoring_{'enabled' if body.monitoring_active else 'disabled'}",
        sensor_id,
        success=True,
    )
    return {"status": "ok", "message": "Sensor monitoring setting updated"}


@app.get("/api/v1/devices")
def get_devices(_: UserModel = Depends(get_current_user), db: Session = Depends(get_db)):
    return [mqtt_bridge._device_to_dict(d) for d in db.query(DeviceModel).all()]


@app.post("/api/v1/devices/{device_id}/command")
def send_device_command(
    device_id: str,
    body: DeviceCommandRequest,
    user: UserModel = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    device = db.get(DeviceModel, device_id)
    if not device:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Device not found")

    # Enforce server-side RBAC
    if user.role_name == "viewer":
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Viewer role is read-only")
    if user.role_name != "admin":
        allowed = json.loads(user.permission.allowed_device_ids_json) if user.permission else []
        if device_id not in allowed:
            raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Device control not permitted")

    cmd = body.command.upper()
    if not mqtt_bridge.adapter.is_command_allowed(device_id, cmd):
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="Unsupported command for device")

    # Preserve Section 18: do not report false execution before ESP32 firmware is reviewed & verified
    if not settings.esp32_firmware_verified and not device.firmware_command_verified:
        write_audit(db, user.username, f"cmd_unverified:{cmd}", device_id, success=False)
        return {
            "request_id": body.request_id,
            "device_id": device_id,
            "status": "firmware_unverified",
            "message": "فریمور موجود ESP32 هنوز بررسی و نگاشت نشده است.",
            "current_state": device.current_state,
        }

    published = mqtt_bridge.publish_device_command(device_id, cmd, body.request_id)
    db.add(
        DeviceHistoryModel(
            device_id=device_id,
            username=user.username,
            command=cmd,
            request_id=body.request_id,
            ack_status="pending_ack" if published else "mqtt_offline",
            recorded_at_ms=utc_now_ms(),
        )
    )
    db.commit()
    write_audit(db, user.username, f"device_cmd:{cmd}", device_id, success=published)

    if not published:
        return {
            "request_id": body.request_id,
            "device_id": device_id,
            "status": "failed",
            "message": "MQTT broker offline; command could not be dispatched to ESP32.",
            "current_state": device.current_state,
        }

    return {
        "request_id": body.request_id,
        "device_id": device_id,
        "status": "pending_ack",
        "message": "فرمان به MQTT ارسال شد؛ در انتظار تأییدیه (ACK) از ESP32.",
        "current_state": device.current_state,
    }


@app.get("/api/v1/alarms")
def list_alarms(_: UserModel = Depends(get_current_user), db: Session = Depends(get_db)):
    rows = db.query(AlarmHistoryModel).order_by(AlarmHistoryModel.timestamp_ms.desc()).limit(200).all()
    return [mqtt_bridge._alarm_to_dict(a) for a in rows]


@app.post("/api/v1/alarms/{alarm_id}/acknowledge")
def acknowledge_alarm(
    alarm_id: str,
    user: UserModel = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    if user.role_name == "viewer" and not (user.permission and user.permission.can_acknowledge_alarms):
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Not permitted to acknowledge alarms")
    alarm = db.get(AlarmHistoryModel, alarm_id)
    if not alarm:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Alarm not found")
    alarm.is_acknowledged = True
    alarm.acknowledged_by = user.username
    alarm.acknowledged_at_ms = utc_now_ms()
    db.commit()
    write_audit(db, user.username, "acknowledge_alarm", alarm_id, success=True)
    return mqtt_bridge._alarm_to_dict(alarm)


@app.get("/api/v1/system/health")
def system_health():
    return mqtt_bridge.health_dict()


@app.get("/api/v1/audit/logs")
def get_audit_logs(_: UserModel = Depends(require_admin), db: Session = Depends(get_db)):
    rows = db.query(AuditLogModel).order_by(AuditLogModel.timestamp_ms.desc()).limit(100).all()
    return [
        {
            "id": r.id,
            "username": r.username,
            "action": r.action,
            "target": r.target,
            "timestamp_ms": r.timestamp_ms,
            "success": r.success,
        }
        for r in rows
    ]


# --- Authenticated Real-Time WebSocket ---


@app.websocket("/ws/realtime")
async def realtime_websocket(ws: WebSocket, db: Session = Depends(get_db)):
    auth_header = ws.headers.get("authorization", "")
    token = auth_header.removeprefix("Bearer ").strip() if auth_header.startswith("Bearer ") else ""
    try:
        user, _ = _resolve_authenticated_user(token, db)
        if user.must_change_password:
            await ws.close(code=4403, reason="Password change required")
            return
    except HTTPException:
        await ws.close(code=4401, reason="Unauthorized")
        return

    await realtime_hub.connect(ws)
    try:
        # Send immediate initial snapshot on connect
        await ws.send_text(
            json.dumps(
                {
                    "type": "telemetry",
                    "sensors": mqtt_bridge._sensors_snapshot_dict(db, utc_now_ms()),
                    "devices": [mqtt_bridge._device_to_dict(d) for d in db.query(DeviceModel).all()],
                    "health": mqtt_bridge.health_dict(),
                }
            )
        )
        while True:
            raw = await ws.receive_text()
            data = json.loads(raw)
            if data.get("type") == "ping":
                await ws.send_text(json.dumps({"type": "pong", "ts": data.get("ts")}))
    except WebSocketDisconnect:
        realtime_hub.disconnect(ws)
    except Exception:
        realtime_hub.disconnect(ws)
