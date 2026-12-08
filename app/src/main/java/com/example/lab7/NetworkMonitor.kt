package com.example.lab7

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

class NetworkMonitor(context: Context) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun isCurrentlyValidatedOnline(): Boolean {
        val activeNetwork = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    val isOnlineFlow: Flow<Boolean> = callbackFlow {
        val initialStatus = isCurrentlyValidatedOnline()
        Log.d("Lab8_NET", "Stan początkowy sieci (VALIDATED): $initialStatus")
        trySend(initialStatus)

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val online = isCurrentlyValidatedOnline()
                Log.d("Lab8_NET", "onAvailable -> online=$online")
                trySend(online)
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                val online =
                    networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                            networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                Log.d("Lab8_NET", "onCapabilitiesChanged -> online=$online")
                trySend(online)
            }

            override fun onLost(network: Network) {
                Log.d("Lab8_NET", "onLost -> online=false")
                trySend(false)
            }

            override fun onUnavailable() {
                Log.d("Lab8_NET", "onUnavailable -> online=false")
                trySend(false)
            }
        }

        connectivityManager.registerDefaultNetworkCallback(callback)
        Log.d("Lab8_NET", "Zarejestrowano NetworkCallback")

        awaitClose {
            connectivityManager.unregisterNetworkCallback(callback)
            Log.d("Lab8_NET", "Wyrejestrowano NetworkCallback (awaitClose)")
        }
    }.distinctUntilChanged()
}