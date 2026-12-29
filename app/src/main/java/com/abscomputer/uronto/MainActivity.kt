package com.abscomputer.uronto

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/**
 * Home + Servers + Packages + Setup guide + Account in one activity with
 * switchable panels (bottom navigation). Structure is deliberately
 * scalable: a new feature = a new panel + a nav entry, a new country =
 * a new entry from the API server list (see Servers.kt).
 *
 * NOTE: visual design is a placeholder from demo v2; final UI follows
 * demo v3 after owner approval.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var session: SessionStore
    private var me: MeResult? = null
    private var packagesLoaded = false
    private var pendingUpdate: UpdateChecker.UpdateInfo? = null

    // Panels
    private lateinit var panelHome: View
    private lateinit var panelServers: View
    private lateinit var panelPackages: View
    private lateinit var panelSetup: View
    private lateinit var panelAccount: View

    // Home views
    private lateinit var btnConnect: Button
    private lateinit var textStatus: TextView
    private lateinit var textGreeting: TextView
    private lateinit var textServerName: TextView
    private lateinit var textPackageName: TextView
    private lateinit var textPackageMeta: TextView
    private lateinit var textHostname: TextView
    private lateinit var bannerUpdate: View
    private lateinit var textUpdateBanner: TextView

    private val vpnPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                startVpn()
            } else {
                toast("VPN অনুমতি না দিলে সংযোগ চালু হবে না।")
                renderVpnState()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager.apply(this)
        session = SessionStore(this)
        if (session.token == null) {
            goLogin()
            return
        }
        setContentView(R.layout.activity_main)
        bindViews()
        wireClicks()

        VpnController.listener = { runOnUiThread { renderVpnState() } }
        VpnController.refreshState(this)
        renderVpnState()
        renderServers()

        // Instant paint from cache, then refresh from the server.
        ApiClient.parseMeCache(session.cachedMeJson)?.let {
            me = it
            renderMe()
            renderServers()
        }
        refreshMe()
        checkForUpdate(manual = false)

        // First run after login: show the one-time Private DNS setup guide.
        if (!session.setupGuideSeen) {
            showPanel(panelSetup, navId = null)
        }
    }

    override fun onResume() {
        super.onResume()
        VpnController.refreshState(this)
        renderVpnState()
    }

    override fun onDestroy() {
        if (VpnController.listener != null) VpnController.listener = null
        super.onDestroy()
    }

    // ------------------------------------------------------------ view setup
    private fun bindViews() {
        panelHome = findViewById(R.id.panelHome)
        panelServers = findViewById(R.id.panelServers)
        panelPackages = findViewById(R.id.panelPackages)
        panelSetup = findViewById(R.id.panelSetup)
        panelAccount = findViewById(R.id.panelAccount)

        btnConnect = findViewById(R.id.btnConnect)
        textStatus = findViewById(R.id.textStatus)
        textGreeting = findViewById(R.id.textGreeting)
        textServerName = findViewById(R.id.textServerName)
        textPackageName = findViewById(R.id.textPackageName)
        textPackageMeta = findViewById(R.id.textPackageMeta)
        textHostname = findViewById(R.id.textHostname)
        bannerUpdate = findViewById(R.id.bannerUpdate)
        textUpdateBanner = findViewById(R.id.textUpdateBanner)

        findViewById<TextView>(R.id.textAccountVersion).text =
            "Uronto VPN v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    }

    private fun wireClicks() {
        findViewById<Button>(R.id.navHome).setOnClickListener {
            showPanel(panelHome, R.id.navHome)
        }
        findViewById<Button>(R.id.navServers).setOnClickListener {
            renderServers()
            showPanel(panelServers, R.id.navServers)
        }
        findViewById<Button>(R.id.navPackages).setOnClickListener {
            showPanel(panelPackages, R.id.navPackages)
            loadPackages() // always live from API
        }
        findViewById<Button>(R.id.navAccount).setOnClickListener {
            showPanel(panelAccount, R.id.navAccount)
        }

        findViewById<View>(R.id.cardServer).setOnClickListener {
            renderServers()
            showPanel(panelServers, R.id.navServers)
        }

        btnConnect.setOnClickListener { onConnectClicked() }
        findViewById<Button>(R.id.btnRenew).setOnClickListener { openUrl(AppConfig.PRODUCT_URL) }
        findViewById<Button>(R.id.btnRefresh).setOnClickListener {
            refreshMe()
            toast("তথ্য রিফ্রেশ হচ্ছে…")
        }
        findViewById<Button>(R.id.btnOpenSetup).setOnClickListener {
            showPanel(panelSetup, navId = null)
        }
        findViewById<Button>(R.id.btnWhatsApp).setOnClickListener { openWhatsApp() }
        findViewById<Button>(R.id.btnUpdateNow).setOnClickListener {
            pendingUpdate?.let { openUrl(it.downloadUrl) }
        }

        // Setup guide
        findViewById<Button>(R.id.btnCopyHostname).setOnClickListener { copyHostname() }
        findViewById<Button>(R.id.btnOpenPrivateDns).setOnClickListener { openPrivateDnsSettings() }
        findViewById<Button>(R.id.btnSetupDone).setOnClickListener {
            session.setupGuideSeen = true
            showPanel(panelHome, R.id.navHome)
        }

        // Account
        findViewById<Button>(R.id.btnAccountSetup).setOnClickListener {
            showPanel(panelSetup, navId = null)
        }
        findViewById<Button>(R.id.btnAccountRenew).setOnClickListener {
            openUrl(AppConfig.PRODUCT_URL)
        }
        findViewById<Button>(R.id.btnAccountWhatsApp).setOnClickListener { openWhatsApp() }
        findViewById<Button>(R.id.btnCheckUpdate).setOnClickListener {
            checkForUpdate(manual = true)
        }
        findViewById<Button>(R.id.btnThemeSystem).setOnClickListener { ThemeManager.set(this, ThemeManager.SYSTEM) }
        findViewById<Button>(R.id.btnThemeDark).setOnClickListener { ThemeManager.set(this, ThemeManager.DARK) }
        findViewById<Button>(R.id.btnThemeLight).setOnClickListener { ThemeManager.set(this, ThemeManager.LIGHT) }
        findViewById<Button>(R.id.btnLogout).setOnClickListener { confirmLogout() }
    }

    private fun showPanel(panel: View, navId: Int?) {
        listOf(panelHome, panelServers, panelPackages, panelSetup, panelAccount)
            .forEach { it.visibility = if (it === panel) View.VISIBLE else View.GONE }
        val navIds = listOf(R.id.navHome, R.id.navServers, R.id.navPackages, R.id.navAccount)
        navIds.forEach { id ->
            findViewById<Button>(id).setTextColor(
                ContextCompat.getColor(
                    this,
                    if (id == navId) R.color.accent_green else R.color.text_muted
                )
            )
        }
    }

    // ------------------------------------------------------------------ data
    private fun refreshMe() {
        val token = session.token ?: return
        ApiClient.me(
            token = token,
            onOk = { result, raw ->
                me = result
                session.cachedMeJson = raw
                renderMe()
                renderServers()
            },
            onErr = { message, httpCode, errorCode ->
                if (errorCode == ApiClient.ERROR_SIGNED_IN_ELSEWHERE) {
                    // Device limit: this phone's token was revoked by a
                    // newer sign-in. Stop the VPN, drop the token and say
                    // so honestly on the login screen.
                    VpnController.disconnect(this)
                    session.clear()
                    goLogin(message)
                } else if (httpCode == 401 || httpCode == 403) {
                    session.clear()
                    toast("লগইন মেয়াদ শেষ, আবার লগইন করুন।")
                    goLogin()
                } else if (me == null) {
                    textPackageName.text = "Could not load · তথ্য লোড হয়নি"
                    textPackageMeta.text = message
                }
            }
        )
    }

    private fun renderMe() {
        val result = me ?: return
        val user = result.user
        val order = result.currentOrder

        textGreeting.text = if (user.name.isNotBlank()) {
            "আসসালামু আলাইকুম\n${user.name}"
        } else {
            "আসসালামু আলাইকুম"
        }

        if (order == null) {
            textPackageName.text = "No package · কোনো প্যাকেজ নেই"
            textPackageMeta.text = "প্যাকেজ কিনলে এখানে মেয়াদ দেখা যাবে।"
            textHostname.text = ""
        } else {
            textPackageName.text = order.packageName.ifBlank { "আমার প্যাকেজ" }
            val meta = StringBuilder()
            order.daysLeft?.let { meta.append("মেয়াদ বাকি $it দিন") }
            if (order.expiresAt.isNotBlank()) {
                if (meta.isNotEmpty()) meta.append(" · ")
                meta.append("শেষ: ${order.expiresAt}")
            }
            if (order.status.isNotBlank() && !order.isActive) {
                if (meta.isNotEmpty()) meta.append(" · ")
                meta.append("অবস্থা: ${order.status}")
            }
            textPackageMeta.text = meta.toString()
            textHostname.text =
                if (order.hostname.isNotBlank()) "hostname: ${order.hostname}" else ""
        }

        // Setup guide hostname
        findViewById<TextView>(R.id.textSetupHostname).text =
            order?.hostname?.takeIf { it.isNotBlank() } ?: "প্যাকেজ চালু হলে hostname এখানে আসবে"

        // Account panel
        findViewById<TextView>(R.id.textAccountName).text =
            user.name.ifBlank { "আমার অ্যাকাউন্ট" }
        val accountMeta = listOf(user.phone, user.email, user.identifier)
            .filter { it.isNotBlank() }.distinct().joinToString(" · ")
        findViewById<TextView>(R.id.textAccountMeta).text = accountMeta

        // Signed-in devices (optional me.devices; hidden when absent).
        val devicesView = findViewById<TextView>(R.id.textAccountDevices)
        if (result.devices.isEmpty()) {
            devicesView.visibility = View.GONE
        } else {
            devicesView.visibility = View.VISIBLE
            devicesView.text = buildString {
                append("Devices · ডিভাইস (1 mobile + 1 computer + 1 browser)")
                result.devices.forEach { device ->
                    append("\n• ")
                    append(device.typeLabel)
                    if (device.name.isNotBlank()) append(" — ").append(device.name)
                    if (device.isCurrent) append(" (This device · এই ডিভাইস)")
                    if (device.lastSeen.isNotBlank()) {
                        append("\n   Last seen · শেষ দেখা: ").append(device.lastSeen)
                    }
                }
            }
        }

        textServerName.text = Servers.selected().displayName
    }

    private fun renderServers() {
        val container = findViewById<LinearLayout>(R.id.serversList)
        container.removeAllViews()
        val inflater = LayoutInflater.from(this)
        Servers.current.forEach { server ->
            val row = inflater.inflate(R.layout.item_server, container, false)
            row.findViewById<TextView>(R.id.textServerCode).text =
                server.countryCode.ifBlank { "—" }
            row.findViewById<TextView>(R.id.textServerItemName).text = server.displayName
            row.findViewById<TextView>(R.id.textServerItemMeta).text = when {
                !server.isOnline -> "শীঘ্রই আসছে"
                server.pingMs != null -> "চালু আছে · ${server.pingMs}ms"
                else -> "চালু আছে"
            }
            val stateView = row.findViewById<TextView>(R.id.textServerItemState)
            val selected = server.id == Servers.selected().id
            stateView.text = when {
                selected -> "✓ বেছে নেওয়া"
                server.isOnline -> "বেছে নিন"
                else -> ""
            }
            stateView.setTextColor(
                ContextCompat.getColor(
                    this,
                    if (selected) R.color.accent_green else R.color.accent_sky
                )
            )
            row.setOnClickListener {
                if (!server.isOnline) {
                    toast("${server.countryBn} সার্ভার শীঘ্রই আসছে।")
                    return@setOnClickListener
                }
                if (VpnController.isUp && server.id != Servers.selectedId) {
                    toast("সার্ভার বদলাতে আগে VPN বন্ধ করুন।")
                    return@setOnClickListener
                }
                Servers.selectedId = server.id
                textServerName.text = server.displayName
                renderServers()
                showPanel(panelHome, R.id.navHome)
            }
            container.addView(row)
        }
    }

    private fun loadPackages() {
        val progress = findViewById<ProgressBar>(R.id.progressPackages)
        val empty = findViewById<TextView>(R.id.textPackagesEmpty)
        val container = findViewById<LinearLayout>(R.id.packagesList)
        progress.visibility = View.VISIBLE
        empty.visibility = View.GONE

        ApiClient.packages(
            onOk = { list ->
                progress.visibility = View.GONE
                packagesLoaded = true
                container.removeAllViews()
                if (list.isEmpty()) {
                    empty.text = "এখন কোনো প্যাকেজ দেখানো যাচ্ছে না। ওয়েবসাইটে দেখুন।"
                    empty.visibility = View.VISIBLE
                    return@packages
                }
                val inflater = LayoutInflater.from(this)
                var lastGroup = ""
                list.forEach { pkg ->
                    if (pkg.groupLabel != lastGroup) {
                        lastGroup = pkg.groupLabel
                        val head = TextView(this)
                        head.text = pkg.groupLabel
                        head.textSize = 16f
                        head.setTypeface(head.typeface, android.graphics.Typeface.BOLD)
                        head.setTextColor(getColor(R.color.text_primary))
                        head.setPadding(4, 26, 4, 10)
                        container.addView(head)
                    }
                    val row = inflater.inflate(R.layout.item_package, container, false)
                    row.findViewById<TextView>(R.id.textPkgName).text = pkg.displayName
                    row.findViewById<TextView>(R.id.textPkgBadge).text = pkg.badge
                    row.findViewById<TextView>(R.id.textPkgPrice).text = pkg.displayPrice
                    val meta = listOf(pkg.durationLabel, pkg.tierLabel)
                        .filter { it.isNotBlank() }.joinToString(" · ")
                    row.findViewById<TextView>(R.id.textPkgMeta).text = meta
                    val body = listOf(pkg.desc) + pkg.features.map { "✓ $it" }
                    row.findViewById<TextView>(R.id.textPkgFeatures).text =
                        body.filter { it.isNotBlank() }.joinToString("\n")
                    row.findViewById<Button>(R.id.btnPkgOrder).setOnClickListener {
                        openUrl(pkg.orderUrl)
                    }
                    container.addView(row)
                }
            },
            onErr = { message ->
                progress.visibility = View.GONE
                empty.text = message
                empty.visibility = View.VISIBLE
            }
        )
    }

    // ------------------------------------------------------------------- VPN
    /** Profile for the selected server, falling back to the order profile. */
    private fun activeProfile(): String {
        val serverProfile = Servers.selected().profile
        if (serverProfile.isNotBlank()) return serverProfile
        return me?.currentOrder?.profile ?: ""
    }

    private fun onConnectClicked() {
        when (VpnController.state) {
            VpnController.State.UP -> {
                VpnController.disconnect(this) { _, _ ->
                    runOnUiThread { renderVpnState() }
                }
            }
            VpnController.State.CONNECTING, VpnController.State.DISCONNECTING -> {
                // Busy; ignore extra taps.
            }
            VpnController.State.DOWN -> {
                val order = me?.currentOrder
                when {
                    order == null ->
                        toast("আগে একটি প্যাকেজ কিনুন, তারপর VPN চালু হবে।")
                    !order.isActive ->
                        toast("প্যাকেজটি চালু নেই। রিনিউ করে আবার চেষ্টা করুন।")
                    activeProfile().isBlank() ->
                        toast(
                            "আপনার প্যাকেজে VPN প্রোফাইল নেই (Smart DNS প্যাকেজ)। " +
                                "bKash hostname দিয়েই চলবে।"
                        )
                    else -> {
                        val prepare = VpnController.prepareIntent(this)
                        if (prepare != null) {
                            vpnPermissionLauncher.launch(prepare)
                        } else {
                            startVpn()
                        }
                    }
                }
            }
        }
    }

    private fun startVpn() {
        renderVpnState()
        VpnController.connect(this, activeProfile()) { success, message ->
            runOnUiThread {
                renderVpnState()
                if (success) {
                    toast("VPN চালু হয়েছে। bKash Smart DNS দিয়ে, Nagad VPN দিয়ে চলবে।")
                } else if (!message.isNullOrBlank()) {
                    toast(message)
                }
            }
        }
        renderVpnState()
    }

    private fun renderVpnState() {
        if (!::btnConnect.isInitialized) return
        when (VpnController.state) {
            VpnController.State.UP -> {
                btnConnect.setBackgroundResource(R.drawable.bg_ring_on)
                btnConnect.text = "Connected\nবন্ধ করতে চাপুন"
                textStatus.text = "Connected · সংযোগ চালু আছে · ${Servers.selected().displayName}"
                textStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_green))
            }
            VpnController.State.CONNECTING -> {
                btnConnect.setBackgroundResource(R.drawable.bg_ring_off)
                btnConnect.text = "Connecting…\nসংযোগ হচ্ছে…"
                textStatus.text = "Connecting… · সংযোগ হচ্ছে, অপেক্ষা করুন…"
                textStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_amber))
            }
            VpnController.State.DISCONNECTING -> {
                btnConnect.text = "Disconnecting…\nবন্ধ হচ্ছে…"
                textStatus.text = "Disconnecting… · সংযোগ বন্ধ হচ্ছে…"
                textStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_amber))
            }
            VpnController.State.DOWN -> {
                btnConnect.setBackgroundResource(R.drawable.bg_ring_off)
                btnConnect.text = "Connect\nচালু করুন"
                textStatus.text = "Disconnected · সংযোগ বন্ধ আছে"
                textStatus.setTextColor(ContextCompat.getColor(this, R.color.text_muted))
            }
        }
    }

    // -------------------------------------------------------------- actions
    private fun copyHostname() {
        val hostname = me?.currentOrder?.hostname.orEmpty()
            .ifBlank { Servers.selected().hostname }
        if (hostname.isBlank()) {
            toast("hostname এখনো আসেনি। প্যাকেজ চালু হলে এখানে পাবেন।")
            return
        }
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Uronto hostname", hostname))
        toast("hostname কপি হয়েছে: $hostname")
    }

    private fun openPrivateDnsSettings() {
        // Direct Private DNS screen where available; fall back gracefully.
        val candidates = listOf(
            Intent("android.settings.PRIVATE_DNS_SETTINGS"),
            Intent(Settings.ACTION_WIRELESS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in candidates) {
            try {
                startActivity(intent)
                return
            } catch (_: Exception) {
                // try next
            }
        }
        toast("সেটিংস খোলা যায়নি। ফোনের Settings → Network → Private DNS-এ যান।")
    }

    private fun openWhatsApp() {
        val text = Uri.encode(AppConfig.WHATSAPP_TEXT)
        openUrl("https://wa.me/${AppConfig.WHATSAPP_NUMBER}?text=$text")
    }

    private fun confirmLogout() {
        AlertDialog.Builder(this)
            .setTitle("লগআউট করবেন?")
            .setMessage("VPN চালু থাকলে তা বন্ধ হয়ে যাবে।")
            .setPositiveButton("লগআউট") { _, _ -> doLogout() }
            .setNegativeButton("না", null)
            .show()
    }

    private fun doLogout() {
        val token = session.token
        VpnController.disconnect(this)
        ApiClient.logout(token) {
            session.clear()
            goLogin()
        }
    }

    // --------------------------------------------------------------- update
    private fun checkForUpdate(manual: Boolean) {
        if (manual) toast("আপডেট দেখা হচ্ছে…")
        UpdateChecker.check(
            currentVersion = BuildConfig.VERSION_NAME,
            onResult = { info ->
                if (info != null) {
                    pendingUpdate = info
                    textUpdateBanner.text =
                        "নতুন সংস্করণ v${info.versionName} এসেছে। এখনই আপডেট করুন।"
                    bannerUpdate.visibility = View.VISIBLE
                    if (manual) showUpdateDialog(info)
                } else if (manual) {
                    toast("আপনি সর্বশেষ সংস্করণেই আছেন (v${BuildConfig.VERSION_NAME})।")
                }
            },
            onError = if (manual) {
                { message: String -> toast(message) }
            } else {
                null
            }
        )
    }

    private fun showUpdateDialog(info: UpdateChecker.UpdateInfo) {
        AlertDialog.Builder(this)
            .setTitle("নতুন সংস্করণ v${info.versionName}")
            .setMessage(
                info.releaseNotes.ifBlank {
                    "Uronto VPN-এর নতুন সংস্করণ এসেছে। ডাউনলোড করে ইনস্টল করুন।"
                }
            )
            .setPositiveButton("ডাউনলোড") { _, _ -> openUrl(info.downloadUrl) }
            .setNegativeButton("পরে", null)
            .show()
    }

    // --------------------------------------------------------------- helpers
    private fun goLogin(message: String? = null) {
        val intent = Intent(this, LoginActivity::class.java)
        if (!message.isNullOrBlank()) {
            intent.putExtra(LoginActivity.EXTRA_LOGIN_MESSAGE, message)
        }
        startActivity(intent)
        finish()
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            toast("লিংক খোলা যায়নি।")
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}
