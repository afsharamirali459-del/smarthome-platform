"""Eclipse Mosquitto MQTT Bridge and WebSocket connection manager."""

from __future__ import annotations

import asyncio
import json
import logging
import uuid
from typing import Any

import paho.mqtt.client as mqtt
from fastapi import WebSocket

from config import get_settings
from database import (
    AlarmHistoryModel,
    DeviceHistoryModel,
    DeviceModel,
    SensorHistoryModel,
    SensorModel,
    SessionLocal,
    utc_now_ms,
)
from esp32_adapter import Esp32CompatibilityAdapter

logger = logging.getLogger("smarthome.mqtt")


class RealtimeHub:
    """Manages multiple concurrent Android WebSocket clients."""

    def __init__(self) -> None:
        self._clients: set[WebSocket] = set()

    async def connect(self, ws: WebSocket) -> None:
        await ws.accept()
        self._clients.add(ws)

    def disconnect(self, ws: WebSocket) -> None:
        self._clients.discard(ws)

    @property
    def client_count(self) -> int:
        return len(self._clients)

    async def broadcast(self, message: dict[str, Any]) -> None:
        dead: list[WebSocket] = []
        raw = json.dumps(message)
        for ws in list(self._clients):
            try:
                await ws.send_text(raw)
            except Exception:
                dead.append(ws)
        for ws in dead:
            self._clients.discard(ws)


class MqttBridge:
    """Connects the FastAPI laptop server to local Eclipse Mosquitto for ESP32 communication."""

    def __init__(self, hub: RealtimeHub) -> None:
        self.settings = get_settings()
        self.hub = hub
        self.adapter = Esp32CompatibilityAdapter(
            firmware_verified=self.settings.esp32_firmware_verified
        )
        self.broker_connected: bool = False
        self.esp32_online: bool = False
        self.last_esp32_heartbeat_ms: int = 0
        self._loop: asyncio.AbstractEventLoop | None = None
        self._client = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2, client_id="smarthome-laptop-server")
        if self.settings.mqtt_username:
            self._client.username_pw_set(self.settings.mqtt_username, self.settings.mqtt_password)
        self._client.on_connect = self._on_connect
        self._client.on_disconnect = self._on_disconnect
        self._client.on_message = self._on_message

    def start(self, loop: asyncio.AbstractEventLoop) -> None:
        self._loop = loop
        try:
            self._client.connect_async(self.settings.mqtt_host, self.settings.mqtt_port, keepalive=30)
            self._client.loop_start()
            logger.info("MQTT bridge connecting to %s:%s", self.settings.mqtt_host, self.settings.mqtt_port)
        except Exception as exc:
            logger.warning("MQTT broker not reachable yet (%s). Server will retry automatically.", exc)

    def stop(self) -> None:
        try:
            self._client.loop_stop()
            self._client.disconnect()
        except Exception:
            pass

    def publish_device_command(self, device_id: str, command: str, request_id: str) -> bool:
        if not self.broker_connected:
            return False
        payload = self.adapter.build_command_payload(device_id, command, request_id)
        info = self._client.publish(self.settings.mqtt_topic_device_commands, payload, qos=1)
        return info.rc == mqtt.MQTT_ERR_SUCCESS

    def _on_connect(self, client, userdata, flags, reason_code, properties) -> None:
        self.broker_connected = True
        topics = [
            (self.settings.mqtt_topic_sensors, 1),
            (self.settings.mqtt_topic_device_status, 1),
            (self.settings.mqtt_topic_device_ack, 1),
            (self.settings.mqtt_topic_system_status, 1),
        ]
        client.subscribe(topics)
        logger.info("Connected to Mosquitto MQTT broker; subscribed to ESP32 topics.")

    def _on_disconnect(self, client, userdata, disconnect_flags, reason_code, properties) -> None:
        self.broker_connected = False
        self.esp32_online = False
        logger.warning("Disconnected from Mosquitto MQTT broker (rc=%s)", reason_code)

    def _on_message(self, client, userdata, msg) -> None:
        topic = msg.topic
        raw = msg.payload.decode("utf-8", errors="ignore")
        now_ms = utc_now_ms()
        self.esp32_online = True
        self.last_esp32_heartbeat_ms = now_ms

        try:
            if topic == self.settings.mqtt_topic_sensors:
                self._handle_sensors(raw, now_ms)
            elif topic == self.settings.mqtt_topic_device_status:
                self._handle_device_status(raw, now_ms)
            elif topic == self.settings.mqtt_topic_device_ack:
                self._handle_device_ack(raw, now_ms)
            elif topic == self.settings.mqtt_topic_system_status:
                data = json.loads(raw)
                self.esp32_online = bool(data.get("online", True))
                self._schedule_broadcast({"type": "system_health", "payload": self.health_dict()})
        except Exception as exc:
            logger.error("Failed to process MQTT message on %s: %s", topic, exc)

    def _handle_sensors(self, raw: str, now_ms: int) -> None:
        parsed = self.adapter.parse_sensor_payload(raw)
        db = SessionLocal()
        triggered_alarms: list[dict[str, Any]] = []
        try:
            # MQ-9 digital gas sensor (0 = danger, 1 = normal)
            mq9 = db.get(SensorModel, "mq9")
            if mq9 and parsed["mq9_digital"] is not None:
                val = int(parsed["mq9_digital"])
                was_alarm = mq9.alarm_active
                mq9.digital_value = val
                mq9.is_online = True
                mq9.updated_at_ms = now_ms
                mq9.alarm_active = (val == 0) and mq9.monitoring_active
                db.add(SensorHistoryModel(sensor_id="mq9", digital_value=val, recorded_at_ms=now_ms))
                if mq9.alarm_active and not was_alarm:
                    alarm = AlarmHistoryModel(
                        id=str(uuid.uuid4()),
                        alarm_type="gas_danger",
                        sensor_name=mq9.name_fa,
                        timestamp_ms=now_ms,
                        is_active=True,
                        details="خروجی دیجیتال سنسور گاز MQ-9 برابر 0 (خطر نشت گاز)",
                    )
                    db.add(alarm)
                    triggered_alarms.append(self._alarm_to_dict(alarm))

            # Flame / Light digital sensor (0 = detected, 1 = no flame)
            flame = db.get(SensorModel, "flame")
            if flame and parsed["flame_digital"] is not None:
                val = int(parsed["flame_digital"])
                was_alarm = flame.alarm_active
                flame.digital_value = val
                flame.is_online = True
                flame.updated_at_ms = now_ms
                flame.alarm_active = (val == 0) and flame.monitoring_active
                db.add(SensorHistoryModel(sensor_id="flame", digital_value=val, recorded_at_ms=now_ms))
                if flame.alarm_active and not was_alarm:
                    alarm = AlarmHistoryModel(
                        id=str(uuid.uuid4()),
                        alarm_type="flame_detected",
                        sensor_name=flame.name_fa,
                        timestamp_ms=now_ms,
                        is_active=True,
                        details="خروجی دیجیتال سنسور شعله برابر 0 (شناسایی شعله)",
                    )
                    db.add(alarm)
                    triggered_alarms.append(self._alarm_to_dict(alarm))

            # W1209 Thermostat (never invent temperature if ESP32 does not report it)
            w1209 = db.get(SensorModel, "w1209")
            if w1209:
                if parsed["w1209_active"] is not None:
                    w1209.is_active = bool(parsed["w1209_active"])
                w1209.temperature_c = parsed["w1209_temp_c"]
                w1209.high_temp_warning = parsed["w1209_high_temp"]
                if parsed["w1209_status_text"] is not None:
                    w1209.status_text = str(parsed["w1209_status_text"])
                w1209.is_online = True
                w1209.updated_at_ms = now_ms
                db.add(
                    SensorHistoryModel(
                        sensor_id="w1209",
                        temperature_c=w1209.temperature_c,
                        status_text=w1209.status_text,
                        recorded_at_ms=now_ms,
                    )
                )

            db.commit()
            sensors_payload = self._sensors_snapshot_dict(db, now_ms)
        finally:
            db.close()

        self._schedule_broadcast(
            {"type": "telemetry", "sensors": sensors_payload, "health": self.health_dict()}
        )
        for alarm_dict in triggered_alarms:
            self._schedule_broadcast({"type": "alarm", "payload": alarm_dict})

    def _handle_device_status(self, raw: str, now_ms: int) -> None:
        data = json.loads(raw)
        items = data.get("devices", [data] if "device_id" in data else [])
        db = SessionLocal()
        try:
            for item in items:
                dev = db.get(DeviceModel, item.get("device_id"))
                if dev:
                    dev.current_state = str(item.get("state", dev.current_state))
                    dev.lcd_line1 = item.get("lcd_line1", dev.lcd_line1)
                    dev.lcd_line2 = item.get("lcd_line2", dev.lcd_line2)
                    dev.is_online = True
                    dev.updated_at_ms = now_ms
            db.commit()
            all_devs = [self._device_to_dict(d) for d in db.query(DeviceModel).all()]
        finally:
            db.close()
        self._schedule_broadcast({"type": "telemetry", "devices": all_devs, "health": self.health_dict()})

    def _handle_device_ack(self, raw: str, now_ms: int) -> None:
        data = json.loads(raw)
        request_id = str(data.get("request_id", ""))
        device_id = str(data.get("device_id", ""))
        status = str(data.get("status", "confirmed"))
        new_state = data.get("state")

        db = SessionLocal()
        try:
            dev = db.get(DeviceModel, device_id)
            if dev and new_state:
                dev.current_state = str(new_state)
                dev.is_online = True
                dev.updated_at_ms = now_ms
            hist = (
                db.query(DeviceHistoryModel)
                .filter(DeviceHistoryModel.request_id == request_id)
                .first()
            )
            if hist:
                hist.ack_status = status
                hist.resulting_state = str(new_state) if new_state else hist.resulting_state
            db.commit()
        finally:
            db.close()

        self._schedule_broadcast(
            {
                "type": "device_ack",
                "payload": {
                    "request_id": request_id,
                    "device_id": device_id,
                    "status": status,
                    "message": data.get("message", "تأییدیه ESP32 دریافت شد"),
                    "current_state": new_state,
                },
            }
        )

    def health_dict(self) -> dict[str, Any]:
        return {
            "server_online": True,
            "esp32_online": self.esp32_online,
            "mqtt_broker_online": self.broker_connected,
            "esp32_firmware_verified": self.settings.esp32_firmware_verified,
            "last_esp32_heartbeat_ms": self.last_esp32_heartbeat_ms,
            "connected_clients": self.hub.client_count,
            "server_version": self.settings.server_version,
        }

    def _schedule_broadcast(self, payload: dict[str, Any]) -> None:
        if self._loop and self._loop.is_running():
            asyncio.run_coroutine_threadsafe(self.hub.broadcast(payload), self._loop)

    @staticmethod
    def _alarm_to_dict(a: AlarmHistoryModel) -> dict[str, Any]:
        return {
            "id": a.id,
            "alarm_type": a.alarm_type,
            "sensor_name": a.sensor_name,
            "timestamp_ms": a.timestamp_ms,
            "is_active": a.is_active,
            "is_acknowledged": a.is_acknowledged,
            "acknowledged_by": a.acknowledged_by,
            "acknowledged_at_ms": a.acknowledged_at_ms,
            "details": a.details,
        }

    @staticmethod
    def _device_to_dict(d: DeviceModel) -> dict[str, Any]:
        return {
            "id": d.id,
            "name_fa": d.name_fa,
            "current_state": d.current_state,
            "lcd_line1": d.lcd_line1,
            "lcd_line2": d.lcd_line2,
            "is_online": d.is_online,
            "firmware_command_verified": d.firmware_command_verified,
            "updated_at_ms": d.updated_at_ms,
        }

    @staticmethod
    def _sensors_snapshot_dict(db, now_ms: int) -> dict[str, Any]:
        mq9 = db.get(SensorModel, "mq9")
        flame = db.get(SensorModel, "flame")
        w1209 = db.get(SensorModel, "w1209")
        return {
            "mq9": {
                "digital_value": mq9.digital_value if mq9 else None,
                "monitoring_active": mq9.monitoring_active if mq9 else True,
                "alarm_active": mq9.alarm_active if mq9 else False,
                "is_online": mq9.is_online if mq9 else False,
                "updated_at_ms": mq9.updated_at_ms if mq9 else 0,
            },
            "flame": {
                "digital_value": flame.digital_value if flame else None,
                "monitoring_active": flame.monitoring_active if flame else True,
                "alarm_active": flame.alarm_active if flame else False,
                "is_online": flame.is_online if flame else False,
                "updated_at_ms": flame.updated_at_ms if flame else 0,
            },
            "w1209": {
                "is_active": w1209.is_active if w1209 else None,
                "temperature_c": w1209.temperature_c if w1209 else None,
                "high_temp_warning": w1209.high_temp_warning if w1209 else False,
                "status_text": w1209.status_text if w1209 else None,
                "is_online": w1209.is_online if w1209 else False,
                "updated_at_ms": w1209.updated_at_ms if w1209 else 0,
            },
            "updated_at_ms": now_ms,
        }
