package com.example.shieldguard.network

import android.content.Context
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import java.io.BufferedReader
import java.io.StringReader

/**
 * Thin wrapper over the official WireGuard library.
 *
 * The config text contains your private key. It is kept in memory only, never written to
 * disk or the database. Android requires VpnService permission first; the UI handles that.
 */
class WireGuardManager(context: Context) {

    private val backend = GoBackend(context.applicationContext)

    private val tunnel = object : Tunnel {
        override fun getName(): String = TUNNEL_NAME
        override fun onStateChange(newState: Tunnel.State) {}
    }

    /** Parses [configText] (a standard wg-quick .conf) and brings the tunnel up. */
    fun connect(configText: String): Tunnel.State {
        val config = Config.parse(BufferedReader(StringReader(configText)))
        return backend.setState(tunnel, Tunnel.State.UP, config)
    }

    fun disconnect(): Tunnel.State = backend.setState(tunnel, Tunnel.State.DOWN, null)

    fun state(): Tunnel.State = backend.getState(tunnel)

    private companion object {
        const val TUNNEL_NAME = "shieldguard"
    }
}
