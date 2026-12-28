package com.abscomputer.uronto

import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * Client for https://abs-computer.com/uronto-api.php
 *
 * Contract (API is being built in parallel - keep this in sync):
 *   POST ?action=login    identifier, password, device_name, device_type
 *                                                       -> {ok, token, user}
 *   GET  ?action=me       Authorization: Bearer token -> {ok, user, orders:[...],
 *                                                          devices:[...] (optional)}
 * Device limit (owner decision 2026-12-29): one mobile + one computer +
 * one browser. A token revoked by a newer login of the same device type
 * gets me -> 401 error="signed_in_elsewhere" + message_bn.
 *   GET  ?action=packages                             -> {ok, packages:[...]}
 *   POST ?action=logout   Authorization: Bearer token -> {ok}
 *
 * All calls run on a background thread; callbacks arrive on the main thread.
 * Errors are reported as human-readable Bengali messages where possible -
 * the server's own "error"/"message" field wins when present.
 */
object ApiClient {

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    class ApiException(
        message: String,
        val httpCode: Int = 0,
        /** Server error code, e.g. "signed_in_elsewhere". Empty if none. */
        val errorCode: String = ""
    ) : Exception(message)

    const val ERROR_SIGNED_IN_ELSEWHERE = "signed_in_elsewhere"
    const val ERROR_DEVICE_NOT_IN_PACKAGE = "device_not_in_package"
    const val MSG_SIGNED_IN_ELSEWHERE =
        "Signed in on another device — please sign in again. · " +
            "অন্য ডিভাইসে লগইন হয়েছে — আবার লগইন করুন।"

    // ---------------------------------------------------------------- login
    fun login(
        identifier: String,
        password: String,
        deviceName: String,
        onOk: (token: String, user: UserInfo) -> Unit,
        onErr: (String) -> Unit
    ) {
        io.execute {
            try {
                val body = formBody(
                    "identifier" to identifier,
                    "password" to password,
                    "device_name" to deviceName.ifBlank { "Android phone" },
                    "device_type" to "android"
                )
                val json = request("login", method = "POST", token = null, form = body)
                ensureOk(json)
                val token = json.optString("token")
                if (token.isBlank()) throw ApiException("সার্ভার টোকেন দেয়নি, আবার চেষ্টা করুন।")
                val user = UserInfo.fromJson(json.optJSONObject("user"))
                main.post { onOk(token, user) }
            } catch (e: Exception) {
                main.post { onErr(friendly(e)) }
            }
        }
    }

    // ------------------------------------------------------------------- me
    fun me(
        token: String,
        onOk: (MeResult, rawJson: String) -> Unit,
        onErr: (String, httpCode: Int, errorCode: String) -> Unit
    ) {
        io.execute {
            try {
                val json = request("me", method = "GET", token = token, form = null)
                ensureOk(json)
                val result = MeResult(
                    user = UserInfo.fromJson(json.optJSONObject("user")),
                    orders = OrderInfo.listFromJson(json.optJSONArray("orders")),
                    devices = DeviceInfo.listFromJson(json.optJSONArray("devices"))
                )
                // Optional future field: server list for country picker.
                Servers.updateFromJson(json.optJSONArray("servers"))
                main.post { onOk(result, json.toString()) }
            } catch (e: Exception) {
                val code = (e as? ApiException)?.httpCode ?: 0
                val errorCode = (e as? ApiException)?.errorCode ?: ""
                main.post { onErr(friendly(e), code, errorCode) }
            }
        }
    }

    /** Parse a cached "me" response (offline / instant paint). */
    fun parseMeCache(raw: String?): MeResult? {
        if (raw.isNullOrBlank()) return null
        return try {
            val json = JSONObject(raw)
            Servers.updateFromJson(json.optJSONArray("servers"))
            MeResult(
                user = UserInfo.fromJson(json.optJSONObject("user")),
                orders = OrderInfo.listFromJson(json.optJSONArray("orders")),
                devices = DeviceInfo.listFromJson(json.optJSONArray("devices"))
            )
        } catch (e: Exception) {
            null
        }
    }

    // ------------------------------------------------------------- packages
    fun packages(
        onOk: (List<PackageInfo>) -> Unit,
        onErr: (String) -> Unit
    ) {
        io.execute {
            try {
                val json = request("packages", method = "GET", token = null, form = null)
                ensureOk(json)
                val list = PackageInfo.listFromJson(json.optJSONArray("packages"))
                main.post { onOk(list) }
            } catch (e: Exception) {
                main.post { onErr(friendly(e)) }
            }
        }
    }

    // --------------------------------------------------------------- logout
    fun logout(token: String?, onDone: () -> Unit) {
        if (token.isNullOrBlank()) {
            onDone()
            return
        }
        io.execute {
            try {
                request("logout", method = "POST", token = token, form = "")
            } catch (_: Exception) {
                // Local logout must succeed even if the server is unreachable.
            }
            main.post { onDone() }
        }
    }

    // -------------------------------------------------------------- internals
    private fun ensureOk(json: JSONObject) {
        val ok = when {
            json.has("ok") -> json.optBoolean("ok", false)
            json.has("success") -> json.optBoolean("success", false)
            else -> true // no flag: presence of payload counts as success
        }
        if (!ok) {
            throw apiError(json, 0, "সার্ভার অনুরোধটি গ্রহণ করেনি।")
        }
    }

    /**
     * Build an ApiException from an error payload. The machine-readable
     * "error" code is kept separately; the human message prefers the
     * server's message fields, except signed_in_elsewhere which always
     * shows our honest English+Bangla line (server sends message_bn too).
     */
    private fun apiError(json: JSONObject, httpCode: Int, fallback: String): ApiException {
        val errorCode = json.optString("error").trim()
        if (errorCode == ERROR_SIGNED_IN_ELSEWHERE) {
            return ApiException(MSG_SIGNED_IN_ELSEWHERE, httpCode, errorCode)
        }
        if (errorCode == ERROR_DEVICE_NOT_IN_PACKAGE) {
            // Package tiers: Mobile / Mobile+Computer /
            // Mobile+Computer+Extension. Login from a device outside
            // the tier is refused (403) — show it honestly, no login.
            val bn = json.optString("message_bn").trim()
                .ifBlank { "আপনার প্যাকেজে এই ডিভাইস নেই — প্যাকেজ আপগ্রেড করুন।" }
            return ApiException(
                "This device is not included in your package — please upgrade your package. · $bn",
                httpCode, errorCode
            )
        }
        val msg = json.optString("message_bn")
            .ifBlank { json.optString("message") }
            .ifBlank { errorCode }
            .ifBlank { fallback }
        return ApiException(msg, httpCode, errorCode)
    }

    private fun friendly(e: Exception): String = when (e) {
        is ApiException -> e.message ?: "সার্ভারে সমস্যা হয়েছে।"
        is java.net.UnknownHostException,
        is java.net.ConnectException,
        is java.net.SocketTimeoutException ->
            "ইন্টারনেট সংযোগ পাওয়া যাচ্ছে না। সংযোগ দেখে আবার চেষ্টা করুন।"
        else -> e.message?.takeIf { it.isNotBlank() }
            ?: "কিছু একটা সমস্যা হয়েছে, আবার চেষ্টা করুন।"
    }

    private fun formBody(vararg pairs: Pair<String, String>): String =
        pairs.joinToString("&") { (k, v) ->
            URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8")
        }

    private fun request(
        action: String,
        method: String,
        token: String?,
        form: String?
    ): JSONObject {
        val url = URL(AppConfig.API_BASE + "?action=" + URLEncoder.encode(action, "UTF-8"))
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "UrontoVPN-Android/0.1.0")
            if (!token.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $token")
            }
            if (method == "POST") {
                doOutput = true
                setRequestProperty(
                    "Content-Type",
                    "application/x-www-form-urlencoded; charset=UTF-8"
                )
            }
        }
        try {
            if (method == "POST") {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                    it.write(form ?: "")
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
            } ?: ""
            val json = try {
                JSONObject(text)
            } catch (_: Exception) {
                throw ApiException(
                    if (code == 401 || code == 403) "লগইন মেয়াদ শেষ, আবার লগইন করুন।"
                    else "সার্ভার থেকে সঠিক উত্তর আসেনি (HTTP $code)।",
                    code
                )
            }
            if (code == 401 || code == 403) {
                throw apiError(json, code, "লগইন মেয়াদ শেষ, আবার লগইন করুন।")
            }
            if (code !in 200..299) {
                throw apiError(json, code, "সার্ভারে সমস্যা হয়েছে (HTTP $code)।")
            }
            return json
        } finally {
            conn.disconnect()
        }
    }
}
