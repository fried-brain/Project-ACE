package com.example.ace.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.vaultDataStore by preferencesDataStore(name = "ace_encrypted_vault")

/**
 * Hardware-backed Android Keystore AES-256-GCM credential vault isolated per authenticated tenant UID.
 * Never logs raw credentials and stores only AES-GCM ciphertext + IV inside app-private DataStore.
 */
class KeystoreVault(private val context: Context) {

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128

        const val KEY_GEMINI_BYOK = "gemini_byok"
        const val KEY_OPENAI = "openai_api_key"
        const val KEY_ANTHROPIC = "anthropic_api_key"
        const val KEY_ELEVENLABS = "elevenlabs_api_key"
        const val KEY_YOUTUBE_API_KEY = "youtube_data_api_key"
        const val KEY_YOUTUBE_OAUTH_TOKEN = "youtube_oauth_token"
        const val KEY_META_IG_TOKEN = "meta_ig_access_token"
        const val KEY_META_IG_USER_ID = "meta_ig_user_id"
        const val KEY_TIKTOK_OAUTH_TOKEN = "tiktok_oauth_token"
        const val KEY_STAGING_UPLOAD_URL = "staging_upload_endpoint"
    }

    private fun keyAliasFor(userId: String): String =
        "ace_vault_aes_${userId.replace(Regex("[^a-zA-Z0-9_]"), "_")}"

    private fun prefKey(userId: String, providerKey: String) =
        stringPreferencesKey("enc_${userId}_${providerKey}")

    private fun getOrCreateSecretKey(userId: String): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val alias = keyAliasFor(userId)
        val existing = keyStore.getKey(alias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(userId: String, plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey(userId))
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteBuffer.allocate(4 + iv.size + ciphertext.size)
            .putInt(iv.size)
            .put(iv)
            .put(ciphertext)
            .array()
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(userId: String, encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        val buffer = ByteBuffer.wrap(combined)
        val ivSize = buffer.int
        require(ivSize in 12..32) { "Invalid GCM IV length" }
        val iv = ByteArray(ivSize)
        buffer.get(iv)
        val ciphertext = ByteArray(buffer.remaining())
        buffer.get(ciphertext)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(userId), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    suspend fun saveSecret(userId: String, providerKey: String, secretValue: String) {
        val trimmed = secretValue.trim()
        require(userId.isNotBlank()) { "Authenticated userId required for vault access" }
        if (trimmed.isEmpty()) {
            revokeSecret(userId, providerKey)
            return
        }
        val encrypted = encrypt(userId, trimmed)
        context.vaultDataStore.edit { prefs ->
            prefs[prefKey(userId, providerKey)] = encrypted
        }
    }

    suspend fun getSecret(userId: String, providerKey: String): String? {
        if (userId.isBlank()) return null
        val encoded = context.vaultDataStore.data
            .map { prefs -> prefs[prefKey(userId, providerKey)] }
            .first() ?: return null
        return runCatching { decrypt(userId, encoded) }.getOrNull()
    }

    suspend fun revokeSecret(userId: String, providerKey: String) {
        context.vaultDataStore.edit { prefs ->
            prefs.remove(prefKey(userId, providerKey))
        }
    }

    suspend fun clearTenantSecrets(userId: String) {
        val prefix = "enc_${userId}_"
        context.vaultDataStore.edit { prefs ->
            val keysToRemove = prefs.asMap().keys.filter { it.name.startsWith(prefix) }
            keysToRemove.forEach { prefs.remove(it) }
        }
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val alias = keyAliasFor(userId)
            if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
        }
    }

    fun maskSecret(secret: String): String {
        val clean = secret.trim()
        return when {
            clean.isEmpty() -> ""
            clean.length <= 6 -> "••••"
            else -> "••••${clean.takeLast(4)}"
        }
    }
}
