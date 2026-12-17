"""Database initialization and seeding script for the SmartHome Laptop Server."""

from __future__ import annotations

import getpass
import json
import os
import sys

from dotenv import load_dotenv

from database import (
    ApplicationSettingModel,
    Base,
    DeviceModel,
    PermissionModel,
    RoleModel,
    SensorModel,
    SessionLocal,
    engine,
    utc_now_ms,
)
from security import hash_password

ALL_DEVICES = [
    ("main_light", "روشنایی اصلی خانه", "BINARY_SWITCH"),
    ("yard_lights", "روشنایی حیاط (۴ LED)", "BINARY_SWITCH"),
    ("ceiling_lights", "روشنایی سقف (۴ LED)", "BINARY_SWITCH"),
    ("main_door_servo", "درب اصلی (سروو SG90)", "SERVO_DOOR"),
    ("roller_shutter", "موتور کرکره برقی", "SHUTTER_MOTOR"),
    ("water_pump", "موتور پمپ آب", "BINARY_SWITCH"),
    ("lcd_display", "نمایشگر LCD", "LCD_READOUT"),
]

DEFAULT_SENSORS = [
    ("mq9", "سنسور گاز MQ-9"),
    ("flame", "سنسور شعله / نور"),
    ("w1209", "ترموستات W1209"),
]


def init_database(initial_admin_password: str | None = None) -> None:
    load_dotenv()
    Base.metadata.create_all(bind=engine)
    db = SessionLocal()
    try:
        # 1. Roles
        for role_name, desc in [
            ("admin", "Complete system administrator access"),
            ("standard", "Authorized device control access"),
            ("viewer", "Read-only monitoring access"),
        ]:
            if not db.query(RoleModel).filter(RoleModel.name == role_name).first():
                db.add(RoleModel(name=role_name, description=desc))
        db.flush()

        # 2. Devices (initial state UNKNOWN until real ESP32 reports)
        for dev_id, name_fa, ctype in ALL_DEVICES:
            if not db.get(DeviceModel, dev_id):
                db.add(
                    DeviceModel(
                        id=dev_id,
                        name_fa=name_fa,
                        control_type=ctype,
                        current_state="UNKNOWN",
                        is_online=False,
                        firmware_command_verified=False,
                        updated_at_ms=0,
                    )
                )

        # 3. Sensors (no fabricated data!)
        for sensor_id, name_fa in DEFAULT_SENSORS:
            if not db.get(SensorModel, sensor_id):
                db.add(
                    SensorModel(
                        id=sensor_id,
                        name_fa=name_fa,
                        digital_value=None,
                        is_active=None,
                        temperature_c=None,
                        monitoring_active=True,
                        alarm_active=False,
                        is_online=False,
                        updated_at_ms=0,
                    )
                )

        # 4. Application Settings
        for key, value in [
            ("stale_timeout_seconds", "5"),
            ("esp32_firmware_verified", "false"),
        ]:
            if not db.get(ApplicationSettingModel, key):
                db.add(ApplicationSettingModel(key=key, value=value, updated_at_ms=utc_now_ms()))

        # 5. Initial Administrator account (username: admin, must_change_password=True)
        from database import UserModel

        existing_admin = db.query(UserModel).filter(UserModel.username == "admin").first()
        if not existing_admin:
            pw = initial_admin_password or os.environ.get("SMARTHOME_INITIAL_ADMIN_PASSWORD", "").strip()
            if not pw:
                if sys.stdin.isatty():
                    pw = getpass.getpass("Enter initial setup password for 'admin' (e.g., 2580): ").strip()
                if not pw:
                    raise RuntimeError(
                        "SMARTHOME_INITIAL_ADMIN_PASSWORD is not set in server/.env. "
                        "Set it in .env or run init_db.py interactively."
                    )
            admin_user = UserModel(
                username="admin",
                password_hash=hash_password(pw),
                role_name="admin",
                is_active=True,
                must_change_password=True,  # Forced password change on first login
            )
            db.add(admin_user)
            db.flush()
            db.add(
                PermissionModel(
                    user_id=admin_user.id,
                    allowed_device_ids_json=json.dumps([d[0] for d in ALL_DEVICES]),
                    can_acknowledge_alarms=True,
                    can_manage_alarm_settings=True,
                    can_manage_users=True,
                    can_manage_config=True,
                )
            )
            print("[OK] Initial administrator 'admin' created with hashed password (must_change_password=True).")
        else:
            print("[INFO] Administrator account 'admin' already exists; preserving existing credentials.")

        db.commit()
        print("[OK] SmartHome SQLite database initialized successfully.")
    finally:
        db.close()


if __name__ == "__main__":
    init_database()
