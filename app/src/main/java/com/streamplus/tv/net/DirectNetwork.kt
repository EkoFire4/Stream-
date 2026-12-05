package com.streamplus.tv.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.net.InetAddress

/**
 * Finds the real connection underneath a VPN. Sports sites such as ESPN refuse VPN addresses,
 * and score data isn't private, so those requests can go out on that connection while the
 * streams keep using the VPN.
 */
class DirectNetwork(context: Context) {
    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    @Suppress("DEPRECATION")
    fun network(): Network? = runCatching {
        val usable = cm?.allNetworks.orEmpty().filter { n ->
            val c = cm?.getNetworkCapabilities(n)
            c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        }
        usable.firstOrNull { cm?.getNetworkCapabilities(it)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true }
            ?: usable.firstOrNull()
    }.getOrNull()

    /** A copy of [base] that bypasses the VPN, or null when there is no other connection to use. */
    fun client(base: OkHttpClient): OkHttpClient? {
        val target = network() ?: return null
        return runCatching {
            base.newBuilder()
                .socketFactory(target.socketFactory)
                .dns(object : Dns {
                    override fun lookup(hostname: String): List<InetAddress> = target.getAllByName(hostname).toList()
                })
                .build()
        }.getOrNull()
    }
}
