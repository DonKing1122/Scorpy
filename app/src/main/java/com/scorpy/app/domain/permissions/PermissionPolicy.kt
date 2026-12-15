package com.scorpy.app.domain.permissions

import android.Manifest
import android.annotation.SuppressLint

/**
 * Single source of truth for runtime permission groups on every supported Android version.
 *
 * - Android 8-11 (API 26-30): location for Bluetooth / Wi-Fi discovery, plus the normal legacy Bluetooth permissions.
 * - Android 12 (API 31-32): BLUETOOTH_SCAN / ADVERTISE / CONNECT and location.
 * - Android 13+ (API 33+): the Bluetooth trio and NEARBY_WIFI_DEVICES; location is not requested.
 */
@SuppressLint("InlinedApi")
object PermissionPolicy {
    fun nearbyPermissions(sdkInt: Int): List<String> = buildList {
        if (sdkInt >= 31) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_ADVERTISE)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (sdkInt >= 33) {
            add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }
        if (sdkInt <= 32) {
            // Android 12 requires both permissions when FINE location is requested.
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun microphonePermissions(): List<String> = listOf(Manifest.permission.RECORD_AUDIO)

    fun notificationPermissions(sdkInt: Int): List<String> =
        if (sdkInt >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()

    /** True on Android 12 and below, where the onboarding flow must explain the location permission. */
    fun requiresLocation(sdkInt: Int): Boolean = sdkInt <= 32

    /** Notification permission exists only on Android 13 and newer; older versions are allowed by default. */
    fun requiresNotificationPermission(sdkInt: Int): Boolean = sdkInt >= 33
}
