package com.anvil.ide

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * "Connect with GitHub": OAuth device flow. The person approves in the browser by typing a short code,
 * so no token is ever copied by hand. Needs the Client ID of an OAuth App with Device Flow enabled
 * (a Client ID is public, there is no secret in the app).
 */
object GitHubAuth {
    class Code(val deviceCode: String, val userCode: String, val uri: String, val interval: Int, val expiresIn: Int)

    private fun post(url: String, form: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 20_000
        c.readTimeout = 30_000
        c.doOutput = true
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("User-Agent", "Anvil-IDE")
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        try {
            c.outputStream.use { it.write(form.toByteArray()) }
            val text = (if (c.responseCode in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
            return try { JSONObject(text) } catch (e: Exception) { throw IOException("HTTP ${c.responseCode}") }
        } finally { c.disconnect() }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun start(clientId: String): Code {
        val j = post("https://github.com/login/device/code", "client_id=${enc(clientId)}&scope=repo")
        if (j.has("error")) throw IOException(j.optString("error_description", j.getString("error")))
        return Code(j.getString("device_code"), j.getString("user_code"), j.getString("verification_uri"), j.optInt("interval", 5), j.optInt("expires_in", 900))
    }

    /** The token when approved, "" while waiting, "slow" when GitHub asks to poll less often. Throws when it can't succeed. */
    fun poll(clientId: String, deviceCode: String): String {
        val j = post(
            "https://github.com/login/oauth/access_token",
            "client_id=${enc(clientId)}&device_code=${enc(deviceCode)}&grant_type=urn:ietf:params:oauth:grant-type:device_code"
        )
        j.optString("access_token").takeIf { it.isNotEmpty() }?.let { return it }
        return when (val e = j.optString("error")) {
            "authorization_pending" -> ""
            "slow_down" -> "slow"
            "expired_token" -> throw IOException("The code expired. Try again.")
            "access_denied" -> throw IOException("Access was denied.")
            else -> throw IOException(j.optString("error_description", e.ifEmpty { "Unexpected answer from GitHub" }))
        }
    }
}
