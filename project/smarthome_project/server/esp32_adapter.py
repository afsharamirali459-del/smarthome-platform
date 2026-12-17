"""
ESP32 Firmware Compatibility Layer.

CRITICAL (Section 18):
- Do NOT assume hardware commands exist until the user's existing ESP32 firmware has been reviewed.
- All MQTT topic mappings and JSON payload adapters live here so integrating the user's
  existing ESP32 code requires zero redesign of the FastAPI server or Android app.
"""

from __future__ import annotations

import json
from dataclasses import dataclass
from typing import Any


@dataclass(frozen=True)
class DeviceCommandMapping:
    device_id: str
    allowed_commands: tuple[str, ...]
    firmware_verified: bool = False


DEFAULT_DEVICE_MAPPINGS: dict[str, DeviceCommandMapping] = {
    "main_light": DeviceCommandMapping("main_light", ("ON", "OFF"), False),
    "yard_lights": DeviceCommandMapping("yard_lights", ("ON", "OFF"), False),
    "ceiling_lights": DeviceCommandMapping("ceiling_lights", ("ON", "OFF"), False),
    "main_door_servo": DeviceCommandMapping("main_door_servo", ("OPEN", "CLOSE"), False),
    "roller_shutter": DeviceCommandMapping("roller_shutter", ("OPEN", "CLOSE", "STOP"), False),
    "water_pump": DeviceCommandMapping("water_pump", ("ON", "OFF"), False),
    "lcd_display": DeviceCommandMapping("lcd_display", (), False),
}


class Esp32CompatibilityAdapter:
    """Translates between normalized SmartHome server structures and ESP32 MQTT JSON payloads."""

    def __init__(self, firmware_verified: bool = False) -> None:
        self.firmware_verified = firmware_verified

    def is_command_allowed(self, device_id: str, command: str) -> bool:
        mapping = DEFAULT_DEVICE_MAPPINGS.get(device_id)
        if not mapping:
            return False
        return command.upper() in mapping.allowed_commands

    def build_command_payload(self, device_id: str, command: str, request_id: str) -> str:
        """
        Build outgoing JSON payload published to smarthome/esp32/devices/commands.
        Update this mapping ONLY after inspecting the user's existing ESP32 firmware.
        """
        payload = {
            "request_id": request_id,
            "device_id": device_id,
            "command": command.upper(),
            "require_ack": True,
        }
        return json.dumps(payload)

    def parse_sensor_payload(self, raw_payload: str) -> dict[str, Any]:
        """
        Parse JSON from smarthome/esp32/sensors.
        Respects hardware rules:
        - MQ-9 digital: 0 = gas danger, 1 = normal
        - Flame digital: 0 = flame detected, 1 = no flame
        - W1209: temperature_c stays None unless explicitly provided by ESP32
        """
        data = json.loads(raw_payload)
        return {
            "mq9_digital": data.get("mq9_digital"),
            "flame_digital": data.get("flame_digital"),
            "w1209_active": data.get("w1209_active"),
            "w1209_temp_c": data.get("w1209_temp_c"),  # Never fabricated
            "w1209_high_temp": bool(data.get("w1209_high_temp", False)),
            "w1209_status_text": data.get("w1209_status_text"),
        }
