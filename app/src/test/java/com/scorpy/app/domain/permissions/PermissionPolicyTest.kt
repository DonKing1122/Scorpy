package com.scorpy.app.domain.permissions

import android.Manifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionPolicyTest {

    @Test
    fun `android 8 to 11 asks only for location plus legacy bluetooth`() {
        val expected = listOf(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION,
        )
        assertEquals(expected, PermissionPolicy.nearbyPermissions(26))
        assertEquals(expected, PermissionPolicy.nearbyPermissions(30))
        assertTrue(PermissionPolicy.requiresLocation(30))
    }

    @Test
    fun `android 12 asks for bluetooth triple and location`() {
        val expected = listOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION,
        )
        assertEquals(expected, PermissionPolicy.nearbyPermissions(31))
        assertEquals(expected, PermissionPolicy.nearbyPermissions(32))
        assertTrue(PermissionPolicy.requiresLocation(32))
    }

    @Test
    fun `android 13 and newer asks for bluetooth triple and nearby wifi without location`() {
        val expected = listOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.NEARBY_WIFI_DEVICES,
        )
        assertEquals(expected, PermissionPolicy.nearbyPermissions(33))
        assertEquals(expected, PermissionPolicy.nearbyPermissions(36))
        assertEquals(expected, PermissionPolicy.nearbyPermissions(37))
        assertFalse(PermissionPolicy.requiresLocation(33))
        assertFalse(PermissionPolicy.requiresLocation(37))
    }

    @Test
    fun `microphone is always requested for calls`() {
        assertEquals(listOf(Manifest.permission.RECORD_AUDIO), PermissionPolicy.microphonePermissions())
    }

    @Test
    fun `notifications permission exists only on android 13 and newer`() {
        assertTrue(PermissionPolicy.notificationPermissions(26).isEmpty())
        assertTrue(PermissionPolicy.notificationPermissions(32).isEmpty())
        assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), PermissionPolicy.notificationPermissions(33))
        assertFalse(PermissionPolicy.requiresNotificationPermission(32))
        assertTrue(PermissionPolicy.requiresNotificationPermission(33))
    }
}
