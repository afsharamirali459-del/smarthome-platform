package com.example

import com.example.data.simulation.SmartHomeSimulationEngine
import com.example.domain.model.AlarmType
import com.example.domain.model.DeviceIds
import com.example.domain.model.ServerConfig
import com.example.domain.model.ConnectionMode
import com.example.domain.model.UserPermissions
import com.example.domain.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartHomeUnitTest {

    @Test
    fun `simulation mode enforces mandatory first login password change and role permissions`() {
        val engine = SmartHomeSimulationEngine()

        val admin = engine.loginSimulatedRole(UserRole.ADMIN, requireFirstPasswordChange = true)
        assertTrue(admin.mustChangePassword)
        assertTrue(admin.canControlDevice(DeviceIds.WATER_PUMP))

        val updatedAdmin = engine.completeSimulatedPasswordChange(admin.id)!!
        assertFalse(updatedAdmin.mustChangePassword)

        val viewer = engine.loginSimulatedRole(UserRole.VIEWER)
        assertFalse(viewer.canControlDevice(DeviceIds.MAIN_LIGHT))
        assertFalse(viewer.canControlDevice(DeviceIds.MAIN_DOOR_SERVO))
    }

    @Test
    fun `simulation mode handles user CRUD and blocks deleting primary admin`() {
        val engine = SmartHomeSimulationEngine()
        val created = engine.addUser(
            username = "ali_home",
            role = UserRole.STANDARD,
            permissions = UserPermissions(allowedDeviceIds = setOf(DeviceIds.MAIN_LIGHT))
        )
        assertTrue(created.isSuccess)
        val user = created.getOrThrow()
        assertTrue(user.canControlDevice(DeviceIds.MAIN_LIGHT))
        assertFalse(user.canControlDevice(DeviceIds.WATER_PUMP))

        assertTrue(engine.deleteUser(1).isFailure) // Primary admin protected
        assertTrue(engine.deleteUser(user.id).isSuccess)
    }

    @Test
    fun `mq9 and flame sensors obey digital polarity 0=danger and w1209 never invents temperature`() {
        val engine = SmartHomeSimulationEngine()
        val initial = engine.getSensors()
        assertEquals(1, initial.mq9.digitalValue)
        assertFalse(initial.mq9.isDanger)
        assertEquals(1, initial.flame.digitalValue)
        assertFalse(initial.flame.isFlameDetected)
        assertNull(initial.thermostat.reportedTemperatureC)

        val gasAlarm = engine.triggerSimulatedAlarm(AlarmType.GAS_DANGER)
        assertTrue(gasAlarm.isSimulated)
        assertEquals(0, engine.getSensors().mq9.digitalValue)
        assertTrue(engine.getSensors().mq9.isDanger)

        engine.clearSimulatedAlarms()
        assertEquals(1, engine.getSensors().mq9.digitalValue)
        assertFalse(engine.getSensors().mq9.isDanger)
    }

    @Test
    fun `server config switches cleanly between local LAN and Tailscale URLs`() {
        val lanConfig = ServerConfig(
            localHost = "192.168.1.50",
            localPort = 8000,
            tailscaleHost = "100.88.10.5",
            tailscalePort = 8000,
            activeConnectionMode = ConnectionMode.LOCAL_LAN
        )
        assertEquals("http://192.168.1.50:8000/", lanConfig.activeBaseUrl)
        assertEquals("ws://192.168.1.50:8000/ws/realtime", lanConfig.activeWebSocketUrl)

        val remoteConfig = lanConfig.copy(activeConnectionMode = ConnectionMode.REMOTE_TAILSCALE)
        assertEquals("http://100.88.10.5:8000/", remoteConfig.activeBaseUrl)
        assertEquals("ws://100.88.10.5:8000/ws/realtime", remoteConfig.activeWebSocketUrl)
    }
}
