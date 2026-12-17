"""Central configuration for the SmartHome Laptop Server."""

from __future__ import annotations

import secrets
from functools import lru_cache
from pydantic import Field
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_prefix="SMARTHOME_",
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )

    app_name: str = "SmartHome Central Server"
    server_version: str = "1.0.0"

    database_url: str = "sqlite:///./smarthome.db"

    jwt_secret: str = Field(default_factory=lambda: secrets.token_urlsafe(48))
    jwt_algorithm: str = "HS256"
    jwt_expire_minutes: int = 720

    host: str = "0.0.0.0"
    port: int = 8000
    cors_origins: str = "http://localhost:8000,http://127.0.0.1:8000"

    mqtt_host: str = "127.0.0.1"
    mqtt_port: int = 1883
    mqtt_username: str = ""
    mqtt_password: str = ""
    mqtt_topic_sensors: str = "smarthome/esp32/sensors"
    mqtt_topic_device_status: str = "smarthome/esp32/devices/status"
    mqtt_topic_device_commands: str = "smarthome/esp32/devices/commands"
    mqtt_topic_device_ack: str = "smarthome/esp32/devices/ack"
    mqtt_topic_system_status: str = "smarthome/esp32/system/status"

    esp32_firmware_verified: bool = False
    command_ack_timeout_seconds: float = 5.0

    @property
    def parsed_cors_origins(self) -> list[str]:
        return [o.strip() for o in self.cors_origins.split(",") if o.strip() and o.strip() != "*"]


@lru_cache
def get_settings() -> Settings:
    settings = Settings()
    if not settings.jwt_secret:
        settings.jwt_secret = secrets.token_urlsafe(48)
    return settings
