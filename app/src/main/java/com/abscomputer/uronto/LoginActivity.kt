package com.abscomputer.uronto

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class LoginActivity : AppCompatActivity() {

    private lateinit var session: SessionStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager.apply(this)
        session = SessionStore(this)

        // Already logged in: go straight home (token validated there).
        if (session.token != null) {
            goHome()
            return
        }

        setContentView(R.layout.activity_login)

        val inputIdentifier = findViewById<EditText>(R.id.inputIdentifier)
        val inputPassword = findViewById<EditText>(R.id.inputPassword)
        val textError = findViewById<TextView>(R.id.textLoginError)
        val progress = findViewById<ProgressBar>(R.id.progressLogin)
        val btnLogin = findViewById<Button>(R.id.btnLogin)

        findViewById<TextView>(R.id.textVersion).text =
            "Uronto VPN v${BuildConfig.VERSION_NAME} · Powered by ABS Computer"

        // e.g. signed out because the account was signed in on another
        // phone (device limit) — show the honest reason on this screen.
        intent.getStringExtra(EXTRA_LOGIN_MESSAGE)
            ?.takeIf { it.isNotBlank() }
            ?.let { showError(textError, it) }

        btnLogin.setOnClickListener {
            val identifier = inputIdentifier.text.toString().trim()
            val password = inputPassword.text.toString()
            textError.visibility = View.GONE

            when {
                identifier.isEmpty() -> showError(textError, "মোবাইল নম্বর বা ইমেইল দিন।")
                password.isEmpty() -> showError(textError, "পাসওয়ার্ড দিন।")
                else -> {
                    btnLogin.isEnabled = false
                    progress.visibility = View.VISIBLE
                    ApiClient.login(
                        identifier = identifier,
                        password = password,
                        deviceName = deviceName(),
                        onOk = { token, _ ->
                            session.token = token
                            goHome()
                        },
                        onErr = { message ->
                            btnLogin.isEnabled = true
                            progress.visibility = View.GONE
                            showError(textError, message)
                        }
                    )
                }
            }
        }

        findViewById<Button>(R.id.btnOpenProduct).setOnClickListener {
            openUrl(AppConfig.PRODUCT_URL)
        }
    }

    /**
     * Best available device name for the device-limit list: the name the
     * owner gave the phone, else manufacturer + model.
     */
    private fun deviceName(): String {
        val given = try {
            Settings.Global.getString(contentResolver, Settings.Global.DEVICE_NAME)
        } catch (_: Exception) {
            null
        }?.trim().orEmpty()
        if (given.isNotBlank()) return given
        val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
        val model = Build.MODEL?.trim().orEmpty()
        return when {
            manufacturer.isBlank() -> model.ifBlank { "Android phone" }
            model.isBlank() -> manufacturer
            model.startsWith(manufacturer, ignoreCase = true) -> model
            else -> "$manufacturer $model"
        }
    }

    private fun showError(view: TextView, message: String) {
        view.text = message
        view.visibility = View.VISIBLE
    }

    private fun goHome() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            // No browser available; nothing sensible to do here.
        }
    }

    companion object {
        const val EXTRA_LOGIN_MESSAGE = "login_message"
    }
}
