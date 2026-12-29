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
            packageName = o.optString("package_name_bn")
                .ifBlank { o.optString("package_name") }
                .ifBlank { o.optString("package_name_en") }
                .ifBlank { o.optString("package") },
            status = o.optString("status"),
            expiresAt = o.optString("expires_at").ifBlank { o.optString("expiry") },
            daysLeft = when {
                o.has("days_left") && !o.isNull("days_left") ->
                    o.optString("days_left").toIntOrNull()
                else -> null
            },
            hostname = o.optString("hostname").trim(),
            // API sends the profile as profile_conf (v0.1.154+); the app
            // read only "profile" until v0.1.4, so Connect wrongly said
            // "no VPN profile" on Combo packages. Old tokens work too:
            // the API maps unknown/android tokens to the android profile.
            profile = o.optString("profile_conf").ifBlank { o.optString("profile") }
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
    val slug: String = "",
    val nameBn: String = "",
    val nameEn: String = "",
    val type: String = "",
    val days: Int? = null,
    val price: String = "",
    val offerPrice: String = "",
    val badge: String = "",
    val desc: String = "",
    val features: List<String> = emptyList(),
    val tierLabel: String = "",
    val durationLabel: String = ""
) {
    val displayName: String get() = nameBn.ifBlank { nameEn }.ifBlank { "প্যাকেজ" }
    val displayPrice: String get() {
        val p = offerPrice.ifBlank { price }
        return when {
            p.isBlank() -> ""
            p == "0" -> "ফ্রি · Free"
            else -> "৳$p"
        }
    }
    /** Group heading on the Packages screen. */
    val groupLabel: String get() = when (type.lowercase()) {
        "smart", "dns", "dns_only" -> "DNS Only — শুধু bKash (VPN নয়)"
        "vpn", "vpn_only" -> "VPN Only — IVAC / Nagad / TallyPay (Smart DNS ছাড়া)"
        "combo" -> "Combo — সব একসাথে (bKash + Nagad + IVAC)"
        else -> "প্যাকেজ · Packages"
    }
    val groupRank: Int get() = when (type.lowercase()) {
        "smart", "dns", "dns_only" -> 0
        "vpn", "vpn_only" -> 1
        "combo" -> 2
        else -> 3
    }
    /** Website order page for exactly this package. */
    val orderUrl: String get() =
        if (slug.isBlank()) AppConfig.PRODUCT_URL
        else AppConfig.PRODUCT_URL + "?package=" + slug + "#order"

    companion object {
        fun fromJson(o: JSONObject): PackageInfo {
            fun str(vararg keys: String): String {
                for (k in keys) { val v = o.optString(k).trim(); if (v.isNotBlank() && v != "null") return v }
                return ""
            }
            fun num(vararg keys: String): String {
                for (k in keys) if (o.has(k) && !o.isNull(k)) {
                    val v = o.optString(k).trim().removeSuffix(".00")
                    if (v.isNotBlank()) return v
                }
                return ""
            }
            val feats = ArrayList<String>()
            for (key in listOf("features_bn", "features", "features_en")) {
                val raw = o.opt(key) ?: continue
                when (raw) {
                    is JSONArray -> for (i in 0 until raw.length())
                        raw.optString(i).takeIf { it.isNotBlank() }?.let { feats.add(it) }
                    is String -> raw.split("\n", ",").map { it.trim() }
                        .filter { it.isNotEmpty() }.forEach { feats.add(it) }
                }
                if (feats.isNotEmpty()) break
            }
            val days = num("days").toIntOrNull()
            val scope = str("device_scope", "scope")
            return PackageInfo(
                slug = str("slug"),
                nameBn = str("name_bn"),
                nameEn = str("name_en", "name"),
                type = str("type"),
                days = days,
                price = num("price_bdt", "price"),
                offerPrice = num("final_price_bdt", "offer_price_bdt", "offer_price"),
                badge = str("badge_bn", "badge", "badge_en"),
                desc = str("desc_bn", "desc", "desc_en", "description_bn"),
                features = feats,
                tierLabel = scopeLabel(scope).ifBlank { tierLabelFromJson(o) },
                durationLabel = durationLabel(str("duration_bn", "duration"), days, slug = str("slug"))
            )
        }

        private fun durationLabel(server: String, days: Int?, slug: String): String {
            if (slug.contains("trial")) return "৩০ মিনিট · 30 minutes"
            return when (days) {
                30, 31 -> "১ মাস · 1 month"
                90, 91 -> "৩ মাস · 3 months"
                180, 182, 183 -> "৬ মাস · 6 months"
                365, 366 -> "১২ মাস · 12 months"
                else -> server.ifBlank { days?.let { "$it দিন" } ?: "" }
            }
        }

        private fun scopeLabel(scope: String): String = when (scope.lowercase()) {
            "mobile" -> "শুধু মোবাইল · Mobile only"
            "computer" -> "শুধু কম্পিউটার · Computer only"
            "extension" -> "শুধু এক্সটেনশন · Extension only"
            "mobile_computer" -> "মোবাইল + কম্পিউটার"
            "mobile_extension" -> "মোবাইল + এক্সটেনশন"
            "computer_extension" -> "কম্পিউটার + এক্সটেনশন"
            "all" -> "মোবাইল + কম্পিউটার + এক্সটেনশন"
            else -> ""
        }

        private fun tierLabelFromJson(o: JSONObject): String {
            for (key in listOf("tier_name","device_tier_name","tier_label","devices_label","device_label","tier","device_tier","plan_tier")) {
                val v = o.optString(key).trim(); if (v.isNotBlank()) return v
            }
            return ""
        }

        fun listFromJson(arr: JSONArray?): List<PackageInfo> {
            if (arr == null) return emptyList()
            val out = ArrayList<PackageInfo>()
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(fromJson(it)) }
            return out.sortedWith(compareBy({ it.groupRank }, { it.days ?: 0 }, { it.displayName }))
        }
    }
}

/**
 * One signed-in device from the optional me.devices list (device limit:
 * one mobile + one computer + one browser). Field names are read
 * defensively, same as the other models.
 */
data class DeviceInfo(
    val type: String = "",
    val name: String = "",
    val lastSeen: String = "",
    val isCurrent: Boolean = false
) {
    val typeLabel: String
        get() = when (type.lowercase()) {
            "android", "mobile", "phone" -> "Mobile · মোবাইল"
            "desktop", "windows", "computer", "pc" -> "Computer · কম্পিউটার"
            "extension", "browser" -> "Browser · ব্রাউজার"
            else -> type.ifBlank { "Device · ডিভাইস" }
        }

    companion object {
        fun fromJson(o: JSONObject): DeviceInfo = DeviceInfo(
            type = o.optString("device_type").ifBlank { o.optString("type") },
            name = o.optString("device_name")
                .ifBlank { o.optString("name") }
                .ifBlank { o.optString("model") },
            lastSeen = o.optString("last_seen")
                .ifBlank { o.optString("last_seen_at") }
                .ifBlank { o.optString("updated_at") },
            isCurrent = o.optBoolean("is_current", false) ||
                o.optBoolean("current", false) ||
                o.optBoolean("this_device", false)
        )

        fun listFromJson(arr: JSONArray?): List<DeviceInfo> {
            if (arr == null) return emptyList()
            val out = ArrayList<DeviceInfo>()
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { out.add(fromJson(it)) }
            }
            return out
        }
    }
}

data class MeResult(
    val user: UserInfo,
    val orders: List<OrderInfo>,
    val devices: List<DeviceInfo> = emptyList()
) {
    /** The order the home screen should drive: active with a VPN
     *  profile first (a customer may hold an older Smart DNS order
     *  beside a Combo), then any active, else first. */
    val currentOrder: OrderInfo?
        get() = orders.firstOrNull { it.isActive && it.hasVpnProfile }
            ?: orders.firstOrNull { it.isActive }
            ?: orders.firstOrNull()
}
