package com.musiclea.app.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.musiclea.app.domain.network.NetworkPolicy

/**
 * Checks Android's [ConnectivityManager] to determine whether the active network is unmetered
 * (Wi-Fi or Ethernet) for the "Solo Wi-Fi" setting.
 */
class AndroidNetworkPolicy(context: Context) : NetworkPolicy {

    private val connectivity =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)

    override fun isUnmeteredConnected(): Boolean {
        val manager = connectivity ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        val hasTransport = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        val notMetered = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        return hasTransport || notMetered
    }
}
