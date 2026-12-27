package com.abscomputer.uronto

import org.json.JSONArray
import org.json.JSONObject

/**
 * Data shapes returned by uronto-api.php.
 * Parsing is defensive: the API is being built in parallel, so numbers may
 * arrive as strings, fields may be missing, and unknown fields are ignored.
 */

data class UserInfo(
    val name: String = "",
    val identifier: String = "",
    val phone: String = "",
    val email: String = ""
) {
    companion object {
        fun fromJson(o: JSONObject?): UserInfo {
            if (o == null) return UserInfo()
            return UserInfo(
                name = o.optString("name").ifBlank { o.optString("full_name") },
                identifier = o.optString("identifier"),
                phone = o.optString("phone").ifBlank { o.optString("mobile") },
                email = o.optString("email")
            )
        }
    }
}

data class OrderInfo(
    val packageName: String = "",
    val status: String = "",
    val expiresAt: String = "",
    val daysLeft: Int? = null,
    val hostname: String = "",
    /** WireGuard client profile text (.conf contents). Empty = Smart DNS only. */
    val profile: String = ""
) {
    val isActive: Boolean
        get() = status.equals("active", true) ||
            status.equals("approved", true) ||
            status.equals("paid", true) ||
            status.equals("running", true)

    val hasVpnProfile: Boolean
        get() = profile.contains("[Interface]", ignoreCase = true) &&
            profile.contains("[Peer]", ignoreCase = true)

    companion object {
        fun fromJson(o: JSONObject): OrderInfo = OrderInfo(
            packageName = o.optString("package_name").ifBlank { o.optString("package") },
            status = o.optString("status"),
            expiresAt = o.optString("expires_at").ifBlank { o.optString("expiry") },
            daysLeft = when {
                o.has("days_left") && !o.isNull("days_left") ->
                    o.optString("days_left").toIntOrNull()
                else -> null
            },
            hostname = o.optString("hostname").trim(),
            profile = o.optString("profile")
        )

        fun listFromJson(arr: JSONArray?): List<OrderInfo> {
            if (arr == null) return emptyList()
            val out = ArrayList<OrderInfo>()
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { out.add(fromJson(it)) }
            }
            return out
        }
    }
}

data class PackageInfo(
    val nameBn: String = "",
    val nameEn: String = "",
    val type: String = "",
    val days: Int? = null,
    val price: String = "",
    val offerPrice: String = "",
    val badge: String = "",
    val features: List<String> = emptyList()
) {
    val displayName: String
        get() = nameBn.ifBlank { nameEn }.ifBlank { "প্যাকেজ" }

    val displayPrice: String
        get() {
            val p = offerPrice.ifBlank { price }
            return if (p.isBlank()) "" else "৳$p"
        }

    companion object {
        fun fromJson(o: JSONObject): PackageInfo {
            val feats = ArrayList<String>()
            val raw = o.opt("features")
            when (raw) {
                is JSONArray -> for (i in 0 until raw.length()) {
                    raw.optString(i).takeIf { it.isNotBlank() }?.let { feats.add(it) }
                }
                is String -> raw.split("\n", ",")
                    .map { it.trim() }.filter { it.isNotEmpty() }
                    .forEach { feats.add(it) }
            }
            return PackageInfo(
                nameBn = o.optString("name_bn"),
                nameEn = o.optString("name_en").ifBlank { o.optString("name") },
                type = o.optString("type"),
                days = o.optString("days").toIntOrNull(),
                price = o.optString("price"),
                offerPrice = o.optString("offer_price"),
                badge = o.optString("badge"),
                features = feats
            )
        }

        fun listFromJson(arr: JSONArray?): List<PackageInfo> {
            if (arr == null) return emptyList()
            val out = ArrayList<PackageInfo>()
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { out.add(fromJson(it)) }
            }
            return out
        }
    }
}

data class MeResult(
    val user: UserInfo,
    val orders: List<OrderInfo>
) {
    /** The order the home screen should drive: first active, else first. */
    val currentOrder: OrderInfo?
        get() = orders.firstOrNull { it.isActive } ?: orders.firstOrNull()
}
