package com.waffil.app.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts API credentials with an AES-256 key held by Android Keystore. */
class SecureApiKeyStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Backward-compatible storage for the original Gemini credential. */
    fun save(apiKey: String) = saveAt(KEY_API_KEY, apiKey)

    fun read(): String? = readAt(KEY_API_KEY)

    fun clear() = clearAt(KEY_API_KEY)

    /** Stores a separate encrypted credential for a provider/key pair. */
    fun save(providerId: String, credentialId: String, apiKey: String) =
        saveAt(providerCredentialKey(providerId, credentialId), apiKey)

    fun read(providerId: String, credentialId: String): String? =
        readAt(providerCredentialKey(providerId, credentialId))

    fun clear(providerId: String, credentialId: String) =
        clearAt(providerCredentialKey(providerId, credentialId))

    private fun saveAt(storageKey: String, apiKey: String) {
        require(apiKey.isNotBlank()) { "API key must not be blank." }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(apiKey.toByteArray(Charsets.UTF_8))
        val payload = listOf(
            Base64.encodeToString(cipher.iv, Base64.NO_WRAP),
            Base64.encodeToString(encrypted, Base64.NO_WRAP)
        ).joinToString(".")
        check(preferences.edit().putString(storageKey, payload).commit()) {
            "Unable to persist the encrypted API credential."
        }
    }

    private fun readAt(storageKey: String): String? {
        val payload = preferences.getString(storageKey, null) ?: return null
        val parts = payload.split(".", limit = 2)
        require(parts.size == 2) { "Stored API credential payload is invalid." }
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val encrypted = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }

    private fun clearAt(storageKey: String) {
        check(preferences.edit().remove(storageKey).commit()) {
            "Unable to clear the encrypted API credential."
        }
    }

    private fun providerCredentialKey(providerId: String, credentialId: String): String {
        require(providerId.matches(PROVIDER_ID_PATTERN)) { "Invalid provider id." }
        require(credentialId.matches(CREDENTIAL_ID_PATTERN)) { "Invalid credential id." }
        return "provider_credential_${providerId}_${credentialId}"
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
            .apply {
                init(
                    KeyGenParameterSpec.Builder(
                        KEY_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                    )
                        .setKeySize(256)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setRandomizedEncryptionRequired(true)
                        .build()
                )
            }.generateKey()
    }

    private companion object {
        const val PREFS_NAME = "waffil_secure_store"
        const val KEY_API_KEY = "encrypted_gemini_api_key"
        const val KEY_ALIAS = "waffil_api_key_aes_v1"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_LENGTH_BITS = 128
        val PROVIDER_ID_PATTERN = Regex("[a-z0-9][a-z0-9._-]{0,63}")
        val CREDENTIAL_ID_PATTERN = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")
    }
}
