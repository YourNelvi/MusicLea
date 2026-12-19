package com.musiclea.app.domain.network

/**
 * Checks whether the current network connection allows starting or running a download.
 */
fun interface NetworkPolicy {
    /** Returns true when an unmetered (Wi-Fi / Ethernet) network is active. */
    fun isUnmeteredConnected(): Boolean
}
