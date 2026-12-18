package com.xanderai.lumaplayer.data.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class LumaPluginCredentials(
    val clientId: String? = null,
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val tokenType: String = "Bearer",
    val expiresAtMs: Long? = null,
    val scope: String? = null,
    val redirectUri: String? = null,
    val authorizationEndpoint: String? = null,
    val tokenEndpoint: String? = null,
    val revocationEndpoint: String? = null,
    val resourceUrl: String? = null,
    val apiKey: String? = null
) {
    fun hasUsableCredential(): Boolean = !accessToken.isNullOrBlank() || !apiKey.isNullOrBlank()
    fun activeBearerSecret(): String? = accessToken?.takeIf { it.isNotBlank() } ?: apiKey?.takeIf { it.isNotBlank() }
    fun isAccessTokenExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        val exp = expiresAtMs ?: return false
        return nowMs >= (exp - 30_000L)
    }
}

/**
 * Almacena credenciales OAuth y tokens de plugins cifrados con AES-256-GCM mediante AndroidKeyStore.
 * Nunca guarda secretos en texto plano en Room ni registra credenciales en logs.
 */
class LumaSecureCredentialStore(context: Context) {

    private companion object {
        const val PREFS_NAME = "luma_ai_plugin_secure_creds"
        const val KEY_ALIAS = "luma_ai_plugin_aes_v1"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE_BYTES = 12
        const val TAG_SIZE_BITS = 128
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    fun saveCredentials(pluginId: String, credentials: LumaPluginCredentials) {
        val json = JSONObject().apply {
            put("clientId", credentials.clientId.orEmpty())
            put("accessToken", credentials.accessToken.orEmpty())
            put("refreshToken", credentials.refreshToken.orEmpty())
            put("tokenType", credentials.tokenType)
            put("expiresAtMs", credentials.expiresAtMs ?: -1L)
            put("scope", credentials.scope.orEmpty())
            put("redirectUri", credentials.redirectUri.orEmpty())
            put("authorizationEndpoint", credentials.authorizationEndpoint.orEmpty())
            put("tokenEndpoint", credentials.tokenEndpoint.orEmpty())
            put("revocationEndpoint", credentials.revocationEndpoint.orEmpty())
            put("resourceUrl", credentials.resourceUrl.orEmpty())
            put("apiKey", credentials.apiKey.orEmpty())
        }.toString()

        val encrypted = encrypt(json.toByteArray(Charsets.UTF_8))
        synchronized(lock) {
            prefs.edit().putString("cred_$pluginId", encrypted).apply()
        }
    }

    fun loadCredentials(pluginId: String): LumaPluginCredentials? {
        val encoded = synchronized(lock) {
            prefs.getString("cred_$pluginId", null)
        } ?: return null

        val plainBytes = runCatching { decrypt(encoded) }.getOrNull() ?: return null
        return runCatching {
            val obj = JSONObject(String(plainBytes, Charsets.UTF_8))
            val exp = obj.optLong("expiresAtMs", -1L).takeIf { it > 0L }
            LumaPluginCredentials(
                clientId = obj.optString("clientId").takeIf { it.isNotBlank() },
                accessToken = obj.optString("accessToken").takeIf { it.isNotBlank() },
                refreshToken = obj.optString("refreshToken").takeIf { it.isNotBlank() },
                tokenType = obj.optString("tokenType", "Bearer").ifBlank { "Bearer" },
                expiresAtMs = exp,
                scope = obj.optString("scope").takeIf { it.isNotBlank() },
                redirectUri = obj.optString("redirectUri").takeIf { it.isNotBlank() },
                authorizationEndpoint = obj.optString("authorizationEndpoint").takeIf { it.isNotBlank() },
                tokenEndpoint = obj.optString("tokenEndpoint").takeIf { it.isNotBlank() },
                revocationEndpoint = obj.optString("revocationEndpoint").takeIf { it.isNotBlank() },
                resourceUrl = obj.optString("resourceUrl").takeIf { it.isNotBlank() },
                apiKey = obj.optString("apiKey").takeIf { it.isNotBlank() }
            )
        }.getOrNull()
    }

    fun clearCredentials(pluginId: String) {
        synchronized(lock) {
            prefs.edit().remove("cred_$pluginId").apply()
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainBytes: ByteArray): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainBytes)
        val combined = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): ByteArray {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        require(combined.size > IV_SIZE_BYTES)
        val iv = combined.copyOfRange(0, IV_SIZE_BYTES)
        val cipherBytes = combined.copyOfRange(IV_SIZE_BYTES, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_SIZE_BITS, iv))
        return cipher.doFinal(cipherBytes)
    }
}
