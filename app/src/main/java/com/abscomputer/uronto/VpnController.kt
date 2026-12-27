package com.abscomputer.uronto

import android.content.Context
import android.content.Intent
import com.wireguard.android.backend.Backend
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import java.io.BufferedReader
import java.io.StringReader
import java.util.concurrent.Executors

/**
 * Owns the WireGuard tunnel (official tunnel library, GoBackend).
 *
 * Proven Uronto design:
 *   - VPN tunnel carries normal traffic (Nagad / TallyPay / IVAC etc.).
 *   - bKash (com.bKash.customerapp) is EXCLUDED from the tunnel and goes
 *     through the customer's Private DNS hostname (Smart DNS) instead,
 *     because bKash blocks VPN traffic.
 *   - One button: this controller is the whole connect/disconnect logic.
 *
 * The profile text comes from the API (order.profile). Before parsing we
 * make sure bKash is in [Interface] ExcludedApplications, merging with any
 * exclusions the server already sent.
 */
object VpnController {

    enum class State { DOWN, CONNECTING, UP, DISCONNECTING }

    @Volatile
    var state: State = State.DOWN
        private set

    val isUp: Boolean get() = state == State.UP

    /** UI listener; invoked on whatever thread changed the state. */
    @Volatile
    var listener: ((State) -> Unit)? = null

    private val io = Executors.newSingleThreadExecutor()

    @Volatile
    private var backend: Backend? = null

    private val tunnel = object : Tunnel {
        override fun getName(): String = AppConfig.TUNNEL_NAME

        override fun onStateChange(newState: Tunnel.State) {
            // GoBackend reports UP/DOWN here; the UI also polls [state].
            if (newState == Tunnel.State.DOWN && state == State.UP) {
                setState(State.DOWN)
            }
        }
    }

    private fun setState(s: State) {
        state = s
        listener?.invoke(s)
    }

    private fun backend(context: Context): Backend {
        return backend ?: synchronized(this) {
            backend ?: GoBackend(context.applicationContext).also { backend = it }
        }
    }

    /**
     * Returns the system VPN-permission intent when permission is still
     * needed, or null when the app may start the VPN right away.
     * The caller must launch the intent and only connect after RESULT_OK.
     */
    fun prepareIntent(context: Context): Intent? =
        GoBackend.VpnService.prepare(context)

    /**
     * Parse a WireGuard .conf profile, forcing bKash exclusion.
     * Throws with a readable message when the profile is invalid.
     */
    fun parseProfile(profileText: String): Config {
        val prepared = ensureBkashExcluded(profileText)
        return try {
            Config.parse(BufferedReader(StringReader(prepared)))
        } catch (e: Exception) {
            throw IllegalArgumentException(
                "VPN প্রোফাইলটি সঠিক নয়। সাপোর্টে জানান। (${e.message ?: "parse error"})"
            )
        }
    }

    /**
     * Insert/merge `ExcludedApplications = com.bKash.customerapp` inside the
     * [Interface] section. Pure text transform so it is easy to unit-test.
     */
    fun ensureBkashExcluded(profileText: String): String {
        val lines = profileText.lines().toMutableList()
        var inInterface = false
        var interfaceHeaderIndex = -1
        var excludedIndex = -1

        for (i in lines.indices) {
            val trimmed = lines[i].trim()
            when {
                trimmed.equals("[Interface]", ignoreCase = true) -> {
                    inInterface = true
                    interfaceHeaderIndex = i
                }
                trimmed.startsWith("[") -> inInterface = false
                inInterface && trimmed.startsWith("ExcludedApplications", ignoreCase = true) -> {
                    excludedIndex = i
                }
            }
        }

        if (interfaceHeaderIndex < 0) {
            throw IllegalArgumentException("VPN প্রোফাইলে [Interface] অংশ নেই।")
        }

        if (excludedIndex >= 0) {
            val existing = lines[excludedIndex].substringAfter("=", "")
                .split(",").map { it.trim() }.filter { it.isNotEmpty() }
            if (AppConfig.BKASH_PACKAGE !in existing) {
                val merged = (existing + AppConfig.BKASH_PACKAGE).joinToString(", ")
                lines[excludedIndex] = "ExcludedApplications = $merged"
            }
        } else {
            lines.add(
                interfaceHeaderIndex + 1,
                "ExcludedApplications = ${AppConfig.BKASH_PACKAGE}"
            )
        }
        return lines.joinToString("\n")
    }

    /**
     * Start the tunnel. Caller must have VPN permission already
     * (see [prepareIntent]). Result arrives via [onResult] on a
     * background thread - post to UI there.
     */
    fun connect(
        context: Context,
        profileText: String,
        onResult: (success: Boolean, message: String?) -> Unit
    ) {
        if (state == State.UP || state == State.CONNECTING) {
            onResult(true, null)
            return
        }
        setState(State.CONNECTING)
        io.execute {
            try {
                val config = parseProfile(profileText)
                val result = backend(context)
                    .setState(tunnel, Tunnel.State.UP, config)
                if (result == Tunnel.State.UP) {
                    setState(State.UP)
                    onResult(true, null)
                } else {
                    setState(State.DOWN)
                    onResult(false, "VPN চালু করা যায়নি, আবার চেষ্টা করুন।")
                }
            } catch (e: Exception) {
                setState(State.DOWN)
                onResult(false, e.message ?: "VPN চালু করা যায়নি।")
            }
        }
    }

    fun disconnect(
        context: Context,
        onResult: (success: Boolean, message: String?) -> Unit = { _, _ -> }
    ) {
        if (state == State.DOWN) {
            onResult(true, null)
            return
        }
        setState(State.DISCONNECTING)
        io.execute {
            try {
                backend(context).setState(tunnel, Tunnel.State.DOWN, null)
                setState(State.DOWN)
                onResult(true, null)
            } catch (e: Exception) {
                setState(State.DOWN)
                onResult(false, e.message)
            }
        }
    }

    /** Re-sync local state with the backend (e.g. after process restart). */
    fun refreshState(context: Context) {
        try {
            val backendState = backend(context).getState(tunnel)
            if (backendState == Tunnel.State.UP && state == State.DOWN) {
                setState(State.UP)
            } else if (backendState == Tunnel.State.DOWN && state == State.UP) {
                setState(State.DOWN)
            }
        } catch (_: Exception) {
            // Backend not ready yet; keep current state.
        }
    }
}
