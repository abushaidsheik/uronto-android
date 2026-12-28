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
    val nameBn: String = "",
    val nameEn: String = "",
    val type: String = "",
    val days: Int? = null,
    val price: String = "",
    val offerPrice: String = "",
    val badge: String = "",
    val features: List<String> = emptyList(),
    /** Device tier label (Mobile / Mobile+Computer / +Extension), if sent. */
    val tierLabel: String = ""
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
                features = feats,
                tierLabel = tierLabelFromJson(o)
            )
        }

        /**
         * Package device tier, read defensively: a ready-made label
         * (tier / tier_name / device_tier / …) wins; otherwise derive it
         * from allowed_devices / device_types or includes_* flags.
         * Empty when the server sends nothing — nothing is invented.
         */
        private fun tierLabelFromJson(o: JSONObject): String {
            for (key in listOf(
                "tier_name", "device_tier_name", "tier_label", "devices_label",
                "device_label", "tier", "device_tier", "plan_tier"
            )) {
                val v = o.optString(key).trim()
                if (v.isNotBlank()) return v
            }
            val kinds = HashSet<String>()
            for (key in listOf("allowed_devices", "device_types", "devices", "allowed_device_types")) {
                val arr = o.optJSONArray(key) ?: continue
                for (i in 0 until arr.length()) {
                    val item = arr.opt(i)
                    val raw = when (item) {
                        is JSONObject -> item.optString("device_type")
                            .ifBlank { item.optString("type") }
                        else -> item?.toString().orEmpty()
                    }.lowercase()
                    when (raw) {
                        "android", "mobile", "phone" -> kinds.add("mobile")
                        "desktop", "windows", "computer", "pc" -> kinds.add("computer")
                        "extension", "browser" -> kinds.add("extension")
                    }
                }
            }
            if (o.optBoolean("includes_mobile", false) ||
                o.optBoolean("allow_mobile", false) ||
                o.optBoolean("mobile", false)
            ) kinds.add("mobile")
            if (o.optBoolean("includes_computer", false) ||
                o.optBoolean("includes_desktop", false) ||
                o.optBoolean("allow_desktop", false) ||
                o.optBoolean("desktop", false)
            ) kinds.add("computer")
            if (o.optBoolean("includes_extension", false) ||
                o.optBoolean("includes_browser", false) ||
                o.optBoolean("allow_extension", false) ||
                o.optBoolean("extension", false)
            ) kinds.add("extension")
            return when {
                kinds.isEmpty() -> ""
                kinds == setOf("mobile") -> "Mobile · মোবাইল"
                kinds == setOf("mobile", "computer") ->
                    "Mobile + Computer · মোবাইল + কম্পিউটার"
                kinds.containsAll(setOf("mobile", "computer", "extension")) ->
                    "Mobile + Computer + Extension · মোবাইল + কম্পিউটার + এক্সটেনশন"
                else -> listOf("mobile", "computer", "extension")
                    .filter { kinds.contains(it) }
                    .joinToString(" + ") { it.replaceFirstChar { c -> c.uppercase() } }
            }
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
