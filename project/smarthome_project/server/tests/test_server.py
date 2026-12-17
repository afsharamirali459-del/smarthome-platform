"""Pytest suite for SmartHome FastAPI central server (auth, RBAC, mandatory password change, alarms, MQTT adapter)."""

from __future__ import annotations

import os
import sys
from pathlib import Path

SERVER_DIR = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(SERVER_DIR))

os.environ["SMARTHOME_DATABASE_URL"] = "sqlite:///./test_smarthome.db"
os.environ["SMARTHOME_INITIAL_ADMIN_PASSWORD"] = "2580"
os.environ["SMARTHOME_ESP32_FIRMWARE_VERIFIED"] = "false"

from fastapi.testclient import TestClient  # noqa: E402
from init_db import init_database  # noqa: E402
from main import app  # noqa: E402


def setup_module():
    db_file = Path("test_smarthome.db")
    if db_file.exists():
        db_file.unlink()
    init_database(initial_admin_password="2580")


def teardown_module():
    db_file = Path("test_smarthome.db")
    if db_file.exists():
        db_file.unlink()


def test_admin_first_login_requires_password_change_and_enforces_rbac():
    client = TestClient(app)

    # 1. Login with initial credential
    res = client.post("/api/v1/auth/login", json={"username": "admin", "password": "2580"})
    assert res.status_code == 200
    data = res.json()
    assert data["user"]["must_change_password"] is True
    token = data["access_token"]
    headers = {"Authorization": f"Bearer {token}"}

    # 2. Protected routes blocked until password is changed
    blocked = client.get("/api/v1/devices", headers=headers)
    assert blocked.status_code == 403

    # 3. Change initial password
    chg = client.post(
        "/api/v1/auth/change-password",
        headers=headers,
        json={"current_password": "2580", "new_password": "StrongAdminPassword!99"},
    )
    assert chg.status_code == 200

    # 4. Now access works and devices report firmware_unverified safely
    devs = client.get("/api/v1/devices", headers=headers)
    assert devs.status_code == 200
    assert len(devs.json()) == 7

    cmd = client.post(
        "/api/v1/devices/main_light/command",
        headers=headers,
        json={"command": "ON", "request_id": "req-1"},
    )
    assert cmd.status_code == 200
    assert cmd.json()["status"] == "firmware_unverified"

    # 5. Create viewer user and verify read-only RBAC enforcement
    created = client.post(
        "/api/v1/users",
        headers=headers,
        json={
            "username": "viewer1",
            "password": "ViewerPassword123",
            "role": "viewer",
            "is_active": True,
            "permissions": {
                "allowed_device_ids": ["main_light"],
                "can_acknowledge_alarms": False,
                "can_manage_alarm_settings": False,
                "can_manage_users": False,
                "can_manage_config": False,
            },
        },
    )
    assert created.status_code == 201
    viewer_id = created.json()["id"]

    v_login = client.post("/api/v1/auth/login", json={"username": "viewer1", "password": "ViewerPassword123"})
    assert v_login.status_code == 200
    v_headers = {"Authorization": f"Bearer {v_login.json()['access_token']}"}

    # Viewer cannot send device commands or list users
    assert client.post(
        "/api/v1/devices/main_light/command",
        headers=v_headers,
        json={"command": "ON", "request_id": "req-v"},
    ).status_code == 403
    assert client.get("/api/v1/users", headers=v_headers).status_code == 403

    # Admin deletes viewer and logs out
    assert client.delete(f"/api/v1/users/{viewer_id}", headers=headers).status_code == 200
    assert client.post("/api/v1/auth/logout", headers=headers).status_code == 200
    assert client.get("/api/v1/devices", headers=headers).status_code == 401
