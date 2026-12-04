package com.anvil.ide

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts small secrets (the GitHub token) with a key that never leaves the Android Keystore. */
object Secrets {
    private const val ALIAS = "anvil_secret_key"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build()
        )
        return g.generateKey()
    }

    fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(c.iv + ct, Base64.NO_WRAP)
    }

    fun decrypt(stored: String): String = try {
        val raw = Base64.decode(stored, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
        String(c.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8)
    } catch (e: Exception) { "" }
}

class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("anvil", Context.MODE_PRIVATE)

    /** "dark" (default) or "light". */
    var theme: String
        get() = sp.getString("theme", "dark") ?: "dark"
        set(v) { sp.edit().putString("theme", v).apply() }

    /** "auto" or a code from T.LANGS. */
    var uiLang: String
        get() = sp.getString("ui_lang", "auto") ?: "auto"
        set(v) { sp.edit().putString("ui_lang", v).apply() }

    var fontSize: Int
        get() = sp.getInt("font_size", 14)
        set(v) { sp.edit().putInt("font_size", v.coerceIn(9, 28)).apply() }

    var tabWidth: Int
        get() = sp.getInt("tab_width", 4)
        set(v) { sp.edit().putInt("tab_width", v.coerceIn(1, 8)).apply() }

    var useTabs: Boolean
        get() = sp.getBoolean("use_tabs", false)
        set(v) { sp.edit().putBoolean("use_tabs", v).apply() }

    var autosave: Boolean
        get() = sp.getBoolean("autosave", true)
        set(v) { sp.edit().putBoolean("autosave", v).apply() }

    var wordWrap: Boolean
        get() = sp.getBoolean("word_wrap", false)
        set(v) { sp.edit().putBoolean("word_wrap", v).apply() }

    var phpUrl: String
        get() = sp.getString("php_url", "") ?: ""
        set(v) { sp.edit().putString("php_url", v.trim()).apply() }

    var storageAsked: Boolean
        get() = sp.getBoolean("storage_asked", false)
        set(v) { sp.edit().putBoolean("storage_asked", v).apply() }

    var currentProject: String
        get() = sp.getString("current_project", "") ?: ""
        set(v) { sp.edit().putString("current_project", v).apply() }

    var splitPreview: Boolean
        get() = sp.getBoolean("split_preview", false)
        set(v) { sp.edit().putBoolean("split_preview", v).apply() }

    var githubToken: String
        get() = Secrets.decrypt(sp.getString("gh_token", "") ?: "")
        set(v) { sp.edit().putString("gh_token", if (v.isEmpty()) "" else Secrets.encrypt(v)).apply() }

    /** Client ID of a GitHub OAuth App (device flow). Not a secret. */
    var oauthClientId: String
        get() = sp.getString("oauth_client_id", "") ?: ""
        set(v) { sp.edit().putString("oauth_client_id", v.trim()).apply() }

    var githubUser: String
        get() = sp.getString("gh_user", "") ?: ""
        set(v) { sp.edit().putString("gh_user", v).apply() }

    /** Open file tabs of a project, newline separated relative paths; the active one is stored separately. */
    fun openFiles(project: String): List<String> =
        (sp.getString("open_$project", "") ?: "").split('\n').filter { it.isNotBlank() }
    fun setOpenFiles(project: String, l: List<String>) { sp.edit().putString("open_$project", l.joinToString("\n")).apply() }
    fun activeFile(project: String): String = sp.getString("active_$project", "") ?: ""
    fun setActiveFile(project: String, f: String) { sp.edit().putString("active_$project", f).apply() }
    fun langOverride(project: String, file: String): String = sp.getString("lang_${project}/$file", "") ?: ""
    fun setLangOverride(project: String, file: String, lang: String) {
        sp.edit().apply { if (lang.isEmpty()) remove("lang_${project}/$file") else putString("lang_${project}/$file", lang) }.apply()
    }
}
