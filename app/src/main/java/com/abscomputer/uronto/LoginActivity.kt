package com.abscomputer.uronto

import android.content.Intent
import android.net.Uri
import android.os.Bundle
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
}
