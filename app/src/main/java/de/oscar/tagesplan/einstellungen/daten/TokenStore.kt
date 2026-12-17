/*
 * GitHub-Token, verschlüsselt gespeichert.
 */
package de.oscar.tagesplan.einstellungen.daten

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * GitHub-Token nur lokal, verschlüsselt mit einem AES-Schlüssel im Android Keystore (verlässt das Gerät nie).
 * Gespeichert wird nur der verschlüsselte Text. Niemals loggen.
 *
 * @param context Android-Context
 */
class TokenStore(context: Context) {
    private val prefs = context.getSharedPreferences("update", Context.MODE_PRIVATE)

    /**
     * Entschlüsselter Token oder null (keiner, oder nicht mehr lesbar).
     *
     * @return Token oder null
     */
    fun load(): String? = prefs.getString(KEY, null)?.let { runCatching { decrypt(it) }.getOrNull() }

    /**
     * Speichert den Token verschlüsselt.
     *
     * @param token GitHub-Token
     */
    fun save(token: String) {
        prefs.edit().putString(KEY, encrypt(token.trim())).apply()
    }

    /** Löscht den gespeicherten Token. */
    fun clear() {
        prefs.edit().remove(KEY).apply()
    }

    /** Schalter „Automatisch nach Updates suchen“, Standard aus. */
    var autoCheck: Boolean
        get() = prefs.getBoolean("autoCheck", false)
        set(value) = prefs.edit().putBoolean("autoCheck", value).apply()

    /**
     * Holt oder erzeugt den AES-Schlüssel im Android Keystore.
     *
     * @return Schlüssel
     */
    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
        }.generateKey()
    }

    /**
     * Verschlüsselt den Token.
     *
     * @param plain Klartext
     * @return Text aus IV und Daten
     */
    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return b64(cipher.iv) + ":" + b64(data)
    }

    /**
     * Entschlüsselt den gespeicherten Text.
     *
     * @param stored gespeicherter Text
     * @return Klartext
     */
    private fun decrypt(stored: String): String {
        val (iv, data) = stored.split(":").map { Base64.decode(it, Base64.NO_WRAP) }
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
        return String(cipher.doFinal(data), Charsets.UTF_8)
    }

    /**
     * Bytes als Base64.
     *
     * @param bytes Rohdaten
     * @return Text
     */
    private fun b64(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)

    /** Feste Namen für Preferences und Keystore. */
    private companion object {
        const val KEY = "token"
        const val ALIAS = "kronos_update_token"
        const val KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
