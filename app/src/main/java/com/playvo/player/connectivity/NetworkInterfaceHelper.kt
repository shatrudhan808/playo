package com.playvo.player.connectivity

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.Inet4Address
import java.net.InetAddress
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NetworkInterfaceHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun hasActiveNetwork(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun isUnmeteredNetwork(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    fun findActiveLocalIpv4Address(): Inet4Address? {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return null
        val network = cm.activeNetwork ?: return null
        val caps = cm.getNetworkCapabilities(network) ?: return null
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        ) {
            return null
        }
        val linkProps = cm.getLinkProperties(network) ?: return null
        return linkProps.linkAddresses
            .mapNotNull { it.address as? Inet4Address }
            .firstOrNull { addr -> isSafeLanIpv4(addr) }
    }

    fun isMulticastCapable(): Boolean {
        if (!isWifiConnected()) return false
        return runCatching {
            java.net.NetworkInterface.getNetworkInterfaces()?.toList()
                ?.any { it.isUp && !it.isLoopback && it.supportsMulticast() } == true
        }.getOrDefault(false)
    }

    companion object {
        fun isSafeLanIpv4(addr: InetAddress): Boolean {
            if (addr !is Inet4Address) return false
            if (addr.isLoopbackAddress || addr.isAnyLocalAddress || addr.isMulticastAddress) return false
            return addr.isSiteLocalAddress || addr.isLinkLocalAddress
        }
    }
}
