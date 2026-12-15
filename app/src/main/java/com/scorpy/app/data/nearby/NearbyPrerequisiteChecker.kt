package com.scorpy.app.data.nearby

import android.bluetooth.BluetoothManager
import android.content.Context
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.location.LocationManagerCompat
import com.scorpy.app.domain.nearby.NearbyPrerequisite
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads the radio and location switches that Nearby Connections needs.
 * Call this only after the nearby runtime permissions are granted: reading Bluetooth state
 * on Android 12+ requires BLUETOOTH_CONNECT.
 */
@Singleton
class NearbyPrerequisiteChecker @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun missingPrerequisites(): Set<NearbyPrerequisite> = buildSet {
        if (!isBluetoothEnabled()) add(NearbyPrerequisite.BLUETOOTH_OFF)
        if (!isWifiEnabled()) add(NearbyPrerequisite.WIFI_OFF)
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2 && !isLocationEnabled()) {
            add(NearbyPrerequisite.LOCATION_OFF)
        }
    }

    private fun isBluetoothEnabled(): Boolean = runCatching {
        context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
    }.getOrDefault(false)

    @Suppress("DEPRECATION")
    private fun isWifiEnabled(): Boolean = runCatching {
        context.getSystemService(WifiManager::class.java)?.isWifiEnabled == true
    }.getOrDefault(false)

    private fun isLocationEnabled(): Boolean = runCatching {
        val manager = context.getSystemService(LocationManager::class.java)
            ?: return@runCatching false
        LocationManagerCompat.isLocationEnabled(manager)
    }.getOrDefault(false)
}
