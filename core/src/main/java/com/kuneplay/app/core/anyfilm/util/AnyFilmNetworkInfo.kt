package com.kuneplay.app.core.anyfilm.util

import android.util.Log
import java.net.Inet4Address
import java.net.NetworkInterface

/** Proxy helper migrated from AnyFilm 4.11 `CastForegroundService.getWifiIpAddress()`. */
object AnyFilmNetworkInfo {
    private const val TAG = "AnyFilmNetworkInfo"

    fun getWifiIpAddress(): String {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val ordered = interfaces.sortedBy { iface ->
                when {
                    iface.name.startsWith("wlan", ignoreCase = true) || iface.name.startsWith("wifi", ignoreCase = true) -> 0
                    iface.name.startsWith("eth", ignoreCase = true) -> 1
                    else -> 2
                }
            }
            for (iface in ordered) {
                if (iface.isLoopback || !iface.isUp) continue
                val addresses = iface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val addr = addresses.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val host = addr.hostAddress ?: ""
                        if (host.isNotBlank() && !host.startsWith("127.") && !host.startsWith("169.254.")) {
                            return host
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting Wi-Fi IP", e)
        }
        return "127.0.0.1"
    }
}
