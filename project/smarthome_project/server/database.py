"""SQLAlchemy database engine and complete SmartHome schema (SQLite default, PostgreSQL-ready)."""

from __future__ import annotations

from datetime import datetime, timezone
from sqlalchemy import (
    Boolean,
    Column,
    DateTime,
    Float,
    ForeignKey,
    Integer,
    String,
    Text,
    create_engine,
)
from sqlalchemy.orm import DeclarativeBase, Session, relationship, sessionmaker

from config import get_settings


def utc_now() -> datetime:
    return datetime.now(timezone.utc)


def utc_now_ms() -> int:
    return int(utc_now().timestamp() * 1000)


class Base(DeclarativeBase):
    pass


class RoleModel(Base):
    __tablename__ = "roles"

    id = Column(Integer, primary_key=True, index=True)
    name = Column(String(32), unique=True, nullable=False, index=True)  # admin, standard, viewer
    description = Column(String(255), default="")


class UserModel(Base):
    __tablename__ = "users"

    id = Column(Integer, primary_key=True, index=True)
    username = Column(String(64), unique=True, nullable=False, index=True)
    password_hash = Column(String(512), nullable=False)
    role_name = Column(String(32), ForeignKey("roles.name"), nullable=False, default="viewer")
    is_active = Column(Boolean, default=True, nullable=False)
    must_change_password = Column(Boolean, default=False, nullable=False)
    last_login_at = Column(DateTime(timezone=True), nullable=True)
    created_at = Column(DateTime(timezone=True), default=utc_now, nullable=False)

    permission = relationship(
        "PermissionModel", back_populates="user", uselist=False, cascade="all, delete-orphan"
    )
    sessions = relationship(
        "SessionModel", back_populates="user", cascade="all, delete-orphan"
    )


class PermissionModel(Base):
    __tablename__ = "permissions"

    id = Column(Integer, primary_key=True, index=True)
    user_id = Column(Integer, ForeignKey("users.id", ondelete="CASCADE"), unique=True, nullable=False)
    allowed_device_ids_json = Column(Text, default="[]", nullable=False)
    can_acknowledge_alarms = Column(Boolean, default=False, nullable=False)
    can_manage_alarm_settings = Column(Boolean, default=False, nullable=False)
    can_manage_users = Column(Boolean, default=False, nullable=False)
    can_manage_config = Column(Boolean, default=False, nullable=False)

    user = relationship("UserModel", back_populates="permission")


class DeviceModel(Base):
    __tablename__ = "devices"

    id = Column(String(64), primary_key=True)
    name_fa = Column(String(128), nullable=False)
    control_type = Column(String(32), nullable=False)
    current_state = Column(String(32), default="UNKNOWN", nullable=False)
    lcd_line1 = Column(String(64), nullable=True)
    lcd_line2 = Column(String(64), nullable=True)
    is_online = Column(Boolean, default=False, nullable=False)
    firmware_command_verified = Column(Boolean, default=False, nullable=False)
    updated_at_ms = Column(Integer, default=0, nullable=False)


class SensorModel(Base):
    __tablename__ = "sensors"

    id = Column(String(32), primary_key=True)  # mq9, flame, w1209
    name_fa = Column(String(128), nullable=False)
    digital_value = Column(Integer, nullable=True)  # 0 = detect/danger, 1 = normal
    is_active = Column(Boolean, nullable=True)
    temperature_c = Column(Float, nullable=True)  # Only set when ESP32 provides it
    high_temp_warning = Column(Boolean, default=False, nullable=False)
    status_text = Column(String(128), nullable=True)
    monitoring_active = Column(Boolean, default=True, nullable=False)
    alarm_active = Column(Boolean, default=False, nullable=False)
    is_online = Column(Boolean, default=False, nullable=False)
    updated_at_ms = Column(Integer, default=0, nullable=False)


class SensorHistoryModel(Base):
    __tablename__ = "sensor_history"

    id = Column(Integer, primary_key=True, index=True)
    sensor_id = Column(String(32), ForeignKey("sensors.id"), nullable=False, index=True)
    digital_value = Column(Integer, nullable=True)
    temperature_c = Column(Float, nullable=True)
    status_text = Column(String(128), nullable=True)
    recorded_at_ms = Column(Integer, default=utc_now_ms, nullable=False, index=True)


class DeviceHistoryModel(Base):
    __tablename__ = "device_history"

    id = Column(Integer, primary_key=True, index=True)
    device_id = Column(String(64), ForeignKey("devices.id"), nullable=False, index=True)
    username = Column(String(64), nullable=False)
    command = Column(String(32), nullable=False)
    request_id = Column(String(64), nullable=False, index=True)
    ack_status = Column(String(32), default="pending_ack", nullable=False)
    resulting_state = Column(String(32), nullable=True)
    recorded_at_ms = Column(Integer, default=utc_now_ms, nullable=False, index=True)


class AlarmHistoryModel(Base):
    __tablename__ = "alarm_history"

    id = Column(String(64), primary_key=True)
    alarm_type = Column(String(32), nullable=False, index=True)
    sensor_name = Column(String(128), nullable=False)
    timestamp_ms = Column(Integer, default=utc_now_ms, nullable=False, index=True)
    is_active = Column(Boolean, default=True, nullable=False)
    is_acknowledged = Column(Boolean, default=False, nullable=False)
    acknowledged_by = Column(String(64), nullable=True)
    acknowledged_at_ms = Column(Integer, nullable=True)
    details = Column(Text, default="", nullable=False)


class SessionModel(Base):
    __tablename__ = "sessions"

    jti = Column(String(64), primary_key=True)
    user_id = Column(Integer, ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    issued_at = Column(DateTime(timezone=True), default=utc_now, nullable=False)
    expires_at = Column(DateTime(timezone=True), nullable=False)
    revoked = Column(Boolean, default=False, nullable=False)
    client_ip = Column(String(64), nullable=True)

    user = relationship("UserModel", back_populates="sessions")


class ApplicationSettingModel(Base):
    __tablename__ = "application_settings"

    key = Column(String(64), primary_key=True)
    value = Column(Text, nullable=False)
    updated_at_ms = Column(Integer, default=utc_now_ms, nullable=False)


class AuditLogModel(Base):
    __tablename__ = "audit_logs"

    id = Column(String(64), primary_key=True)
    username = Column(String(64), nullable=False, index=True)
    action = Column(String(128), nullable=False)
    target = Column(String(128), nullable=False)
    timestamp_ms = Column(Integer, default=utc_now_ms, nullable=False, index=True)
    success = Column(Boolean, default=True, nullable=False)


settings = get_settings()
connect_args = {"check_same_thread": False} if settings.database_url.startswith("sqlite") else {}
engine = create_engine(settings.database_url, connect_args=connect_args, future=True)
SessionLocal = sessionmaker(bind=engine, autoflush=False, autocommit=False, class_=Session)


def get_db():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()
