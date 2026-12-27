package com.abscomputer.uronto

import org.json.JSONArray

/**
 * Scalable server / country list.
 *
 * Today only Bangladesh (Dhaka) is live. The structure already supports
 * many countries and many servers per country so new locations are a
 * server-side change, not an app redesign:
 *
 *   - The API may return a "servers" array inside action=me:
 *       [{id, country_bn, country_en, country_code, city_bn, city_en,
 *         status ("online"/"soon"/"maintenance"), ping_ms,
 *         hostname, profile}]
 *   - When the API sends nothing, the built-in default list below is used
 *     (Bangladesh active, a few "শীঘ্রই আসছে" placeholders).
 *
 * A server with its own profile/hostname overrides the order's values when
 * selected; empty means "use the order's profile/hostname" (current flow).
 */
data class ServerInfo(
    val id: String,
    val countryBn: String,
    val countryEn: String,
    val countryCode: String, // ISO 3166-1 alpha-2, e.g. "BD" - for flag/labels
    val cityBn: String = "",
    val cityEn: String = "",
    val status: String = "online", // online | soon | maintenance
    val pingMs: Int? = null,
    val hostname: String = "",
    val profile: String = ""
) {
    val isOnline: Boolean get() = status.equals("online", true)
    val displayName: String
        get() = listOf(countryBn, cityBn).filter { it.isNotBlank() }.joinToString(" · ")
}

object Servers {

    /** Built-in fallback until the API serves the list. */
    val defaults: List<ServerInfo> = listOf(
        ServerInfo(
            id = "bd-dhaka-1",
            countryBn = "বাংলাদেশ", countryEn = "Bangladesh", countryCode = "BD",
            cityBn = "ঢাকা", cityEn = "Dhaka", status = "online"
        ),
        // Placeholders showing where future countries slot in.
        // They render as "শীঘ্রই আসছে" and cannot be selected.
        ServerInfo(
            id = "in-soon", countryBn = "ভারত", countryEn = "India",
            countryCode = "IN", status = "soon"
        ),
        ServerInfo(
            id = "sg-soon", countryBn = "সিঙ্গাপুর", countryEn = "Singapore",
            countryCode = "SG", status = "soon"
        )
    )

    @Volatile
    var current: List<ServerInfo> = defaults
        private set

    @Volatile
    var selectedId: String = defaults.first().id

    fun selected(): ServerInfo =
        current.firstOrNull { it.id == selectedId && it.isOnline }
            ?: current.firstOrNull { it.isOnline }
            ?: defaults.first()

    /** Replace the list when the API provides one; ignore empty/invalid. */
    fun updateFromJson(arr: JSONArray?) {
        if (arr == null || arr.length() == 0) return
        val parsed = ArrayList<ServerInfo>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val code = o.optString("country_code").uppercase()
            parsed.add(
                ServerInfo(
                    id = o.optString("id").ifBlank { "server-$i" },
                    countryBn = o.optString("country_bn")
                        .ifBlank { o.optString("country") },
                    countryEn = o.optString("country_en"),
                    countryCode = code,
                    cityBn = o.optString("city_bn").ifBlank { o.optString("city") },
                    cityEn = o.optString("city_en"),
                    status = o.optString("status").ifBlank { "online" },
                    pingMs = o.optString("ping_ms").toIntOrNull(),
                    hostname = o.optString("hostname").trim(),
                    profile = o.optString("profile")
                )
            )
        }
        if (parsed.isNotEmpty()) {
            current = parsed
            if (parsed.none { it.id == selectedId }) {
                selectedId = parsed.firstOrNull { it.isOnline }?.id ?: parsed.first().id
            }
        }
    }
}
