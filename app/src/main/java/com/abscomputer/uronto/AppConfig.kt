package com.abscomputer.uronto

/**
 * Single place for every server / brand constant.
 * Change values here only - screens must not hard-code URLs.
 */
object AppConfig {

    /** App API endpoint (built in parallel on the ABS panel). */
    const val API_BASE = "https://abs-computer.com/uronto-api.php"

    /** Public product page: renew / buy / register happens in the browser. */
    const val PRODUCT_URL = "https://abs-computer.com/uronto-vpn.php"

    /**
     * WhatsApp support number in international format, digits only.
     * Taken from the owner's existing support number used in ABS posts.
     * Change here if the support number changes.
     */
    const val WHATSAPP_NUMBER = "8801720992323"
    const val WHATSAPP_TEXT = "আসসালামু আলাইকুম, Uronto VPN নিয়ে সাহায্য দরকার।"

    /**
     * bKash must NOT go through the VPN tunnel: bKash blocks VPN traffic,
     * it works through the customer's Private DNS (Smart DNS) hostname.
     * This package is always added to WireGuard ExcludedApplications.
     */
    const val BKASH_PACKAGE = "com.bKash.customerapp"

    /**
     * WireGuard tunnel name. Must match [a-zA-Z0-9_=+.-]{1,15} (no spaces),
     * otherwise the tunnel library rejects it at runtime.
     */
    const val TUNNEL_NAME = "UrontoVPN"

    /**
     * GitHub repository that publishes release APKs (auto-update check).
     * TODO(owner): confirm the repo name when the project is pushed;
     * until then the update check simply finds nothing.
     */
    const val GITHUB_REPO = "abushaidsheik/uronto-android"
}
