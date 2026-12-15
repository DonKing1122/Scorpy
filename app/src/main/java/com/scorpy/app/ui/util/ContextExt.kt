package com.scorpy.app.ui.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.scorpy.app.domain.nearby.NearbyPrerequisite

fun Context.hasAllPermissions(permissions: List<String>): Boolean =
    permissions.all { permission ->
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

/** Opens this app's system settings page so the user can grant a permanently denied permission. */
fun Context.openAppSettings() {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", packageName, null),
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    startActivity(intent)
}

/** Opens the matching system page so the user can switch on a radio or location needed by Nearby. */
fun Context.openNearbyPrerequisiteSettings(prerequisite: NearbyPrerequisite) {
    val action = when (prerequisite) {
        NearbyPrerequisite.BLUETOOTH_OFF -> Settings.ACTION_BLUETOOTH_SETTINGS
        NearbyPrerequisite.WIFI_OFF -> Settings.ACTION_WIFI_SETTINGS
        NearbyPrerequisite.LOCATION_OFF -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
    }
    runCatching {
        startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
