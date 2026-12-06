/*
 * Velune - by Nikhil
 * Nikhil
 * Licensed Under GPL-3.0
 */



package com.nikhil.yt.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.LinkProperties
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Simple NetworkConnectivityObserver based on OuterTune's implementation
 * Provides network connectivity monitoring for auto-play functionality
 */
class NetworkConnectivityObserver(context: Context) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val initialNetwork = connectivityManager.activeNetwork
    private val _networkStatus =
        MutableStateFlow(hasInternetRoute(initialNetwork))
    val networkStatus: StateFlow<Boolean> = _networkStatus.asStateFlow()

    /*
     * A VPN hand-off can keep INTERNET available while changing the default
     * Android Network (and therefore the public exit IP). A Boolean online /
     * offline signal cannot represent that transition, so playback also gets
     * the stable network handle and may discard only network-bound state.
     */
    private val _activeNetworkId =
        MutableStateFlow(initialNetwork?.networkHandle)
    val activeNetworkId: StateFlow<Long?> = _activeNetworkId.asStateFlow()

    // Proxy changes are observable even when the default Network handle is unchanged.
    // Keep the proxy value private to route comparison; never log it or probe public IPs.
    internal data class Route(val handle: Long, private val proxy: android.net.ProxyInfo?) {
        override fun toString() = "Route(redacted)"
    }
    private val _activeRoute = MutableStateFlow(initialNetwork?.let {
        Route(it.networkHandle, connectivityManager.getLinkProperties(it)?.httpProxy)
    })
    internal val activeRoute: StateFlow<Route?> = _activeRoute.asStateFlow()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            publish(network)
        }

        override fun onLost(network: Network) {
            if (_activeNetworkId.value == network.networkHandle) {
                publish(connectivityManager.activeNetwork)
            }
        }

        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
            if (_activeNetworkId.value == network.networkHandle) {
                _activeRoute.value = Route(network.networkHandle, linkProperties.httpProxy)
            }
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities,
        ) {
            if (_activeNetworkId.value == network.networkHandle) {
                publish(network, networkCapabilities)
            }
        }
    }

    init {
        try {
            /*
             * Observe the default route, not every network that happens to
             * exist. With registerNetworkCallback an old Wi-Fi/VPN onLost
             * event could incorrectly mark the new active VPN as offline.
             */
            connectivityManager.registerDefaultNetworkCallback(networkCallback)
        } catch (_: Exception) {
            _networkStatus.value = isCurrentlyConnected()
        }
    }

    fun unregister() {
        runCatching {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        }
    }

    /**
     * Check current connectivity state synchronously
     */
    fun isCurrentlyConnected(): Boolean =
        hasInternetRoute(connectivityManager.activeNetwork)

    private fun publish(
        network: Network?,
        capabilities: NetworkCapabilities? =
            network?.let { connectivityManager.getNetworkCapabilities(it) },
    ) {
        val handle = network?.networkHandle
        if (_activeNetworkId.value != handle) {
            _activeRoute.value = network?.let { Route(it.networkHandle, connectivityManager.getLinkProperties(it)?.httpProxy) }
        }
        _activeNetworkId.value = handle
        _networkStatus.value = hasInternetRoute(capabilities)
    }

    private fun hasInternetRoute(network: Network?): Boolean =
        hasInternetRoute(
            network?.let { connectivityManager.getNetworkCapabilities(it) },
        )

    private fun hasInternetRoute(
        capabilities: NetworkCapabilities?,
    ): Boolean =
        capabilities?.let {
            // Android validation probes are not proof of YouTube reachability.
            // A configured Internet route may work through a VPN without VALIDATED.
            it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } == true
}
