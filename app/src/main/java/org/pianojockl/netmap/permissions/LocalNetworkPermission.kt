package org.pianojockl.netmap.permissions

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

object LocalNetworkPermission {
    const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
    const val NEARBY_WIFI_DEVICES = "android.permission.NEARBY_WIFI_DEVICES"

    fun permissionForSdk(sdkInt: Int = Build.VERSION.SDK_INT): String? = when {
        sdkInt >= 37 -> ACCESS_LOCAL_NETWORK
        sdkInt >= 33 -> NEARBY_WIFI_DEVICES
        else -> null
    }

    fun hasPermission(context: Context): Boolean {
        val permission = permissionForSdk() ?: return true
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }
}
