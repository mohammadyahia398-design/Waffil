package com.waffil.app.core.security

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ProviderCredential(
    val credentialId: String,
    val providerId: String,
    val enabled: Boolean = true,
    val lastUsedAtMillis: Long = 0L,
    val consecutiveTransientFailures: Int = 0
)

interface ProviderCredentialIndex {
    suspend fun add(credential: ProviderCredential)
    suspend fun list(providerId: String): List<ProviderCredential>
    suspend fun update(credential: ProviderCredential)
    suspend fun remove(providerId: String, credentialId: String)
    suspend fun providerCooldownUntil(providerId: String): Long
    suspend fun setProviderCooldownUntil(providerId: String, untilMillis: Long)
}

/** Persists identifiers and health metadata only; never stores API secrets. */
class SharedPreferencesProviderCredentialIndex(context: Context) : ProviderCredentialIndex {
    private val preferences = context.applicationContext.getSharedPreferences(INDEX_PREFS, Context.MODE_PRIVATE)

    override suspend fun add(credential: ProviderCredential) = withContext(Dispatchers.IO) {
        validate(credential.providerId, credential.credentialId)
        val key = idsKey(credential.providerId)
        val ids = preferences.getStringSet(key, emptySet()).orEmpty().toMutableSet()
        ids += credential.credentialId
        check(preferences.edit()
            .putStringSet(key, ids)
            .putBoolean(enabledKey(credential), credential.enabled)
            .putLong(lastUsedKey(credential), credential.lastUsedAtMillis)
            .putInt(failuresKey(credential), credential.consecutiveTransientFailures)
            .commit()) { "Unable to save provider credential metadata." }
    }

    override suspend fun list(providerId: String): List<ProviderCredential> = withContext(Dispatchers.IO) {
        require(providerId.matches(PROVIDER_ID_PATTERN)) { "Invalid provider id." }
        preferences.getStringSet(idsKey(providerId), emptySet()).orEmpty().map { id ->
            val item = ProviderCredential(id, providerId)
            item.copy(
                enabled = preferences.getBoolean(enabledKey(item), true),
                lastUsedAtMillis = preferences.getLong(lastUsedKey(item), 0L),
                consecutiveTransientFailures = preferences.getInt(failuresKey(item), 0)
            )
        }
    }

    override suspend fun update(credential: ProviderCredential) = withContext(Dispatchers.IO) {
        validate(credential.providerId, credential.credentialId)
        val ids = preferences.getStringSet(idsKey(credential.providerId), emptySet()).orEmpty()
        require(credential.credentialId in ids) { "Unknown provider credential." }
        check(preferences.edit()
            .putBoolean(enabledKey(credential), credential.enabled)
            .putLong(lastUsedKey(credential), credential.lastUsedAtMillis)
            .putInt(failuresKey(credential), credential.consecutiveTransientFailures)
            .commit()) { "Unable to update provider credential metadata." }
    }

    override suspend fun remove(providerId: String, credentialId: String) = withContext(Dispatchers.IO) {
        validate(providerId, credentialId)
        val key = idsKey(providerId)
        val ids = preferences.getStringSet(key, emptySet()).orEmpty().toMutableSet()
        ids.remove(credentialId)
        val item = ProviderCredential(credentialId, providerId)
        check(preferences.edit()
            .putStringSet(key, ids)
            .remove(enabledKey(item))
            .remove(lastUsedKey(item))
            .remove(failuresKey(item))
            .commit()) { "Unable to remove provider credential metadata." }
    }

    override suspend fun providerCooldownUntil(providerId: String): Long = withContext(Dispatchers.IO) {
        require(providerId.matches(PROVIDER_ID_PATTERN)) { "Invalid provider id." }
        preferences.getLong(cooldownKey(providerId), 0L)
    }

    override suspend fun setProviderCooldownUntil(providerId: String, untilMillis: Long) = withContext(Dispatchers.IO) {
        require(providerId.matches(PROVIDER_ID_PATTERN)) { "Invalid provider id." }
        check(preferences.edit().putLong(cooldownKey(providerId), untilMillis).commit()) {
            "Unable to update provider cooldown."
        }
    }

    private fun validate(providerId: String, credentialId: String) {
        require(providerId.matches(PROVIDER_ID_PATTERN)) { "Invalid provider id." }
        require(credentialId.matches(CREDENTIAL_ID_PATTERN)) { "Invalid credential id." }
    }

    private fun idsKey(providerId: String) = "ids:$providerId"
    private fun cooldownKey(providerId: String) = "cooldown:$providerId"
    private fun enabledKey(value: ProviderCredential) = "enabled:${value.providerId}:${value.credentialId}"
    private fun lastUsedKey(value: ProviderCredential) = "last_used:${value.providerId}:${value.credentialId}"
    private fun failuresKey(value: ProviderCredential) = "failures:${value.providerId}:${value.credentialId}"

    private companion object {
        const val INDEX_PREFS = "waffil_provider_credential_index"
        val PROVIDER_ID_PATTERN = Regex("[a-z0-9][a-z0-9._-]{0,63}")
        val CREDENTIAL_ID_PATTERN = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")
    }
}

class ProviderCredentialVault(
    private val secureStore: SecureApiKeyStore,
    private val index: ProviderCredentialIndex
) {
    suspend fun add(providerId: String, credentialId: String, secret: String) = withContext(Dispatchers.IO) {
        require(secret.isNotBlank())
        secureStore.save(providerId, credentialId, secret)
        try {
            index.add(ProviderCredential(credentialId, providerId))
        } catch (error: Throwable) {
            secureStore.clear(providerId, credentialId)
            throw error
        }
    }

    suspend fun read(providerId: String, credentialId: String): String? = withContext(Dispatchers.IO) {
        secureStore.read(providerId, credentialId)
    }

    suspend fun list(providerId: String): List<ProviderCredential> = index.list(providerId)

    suspend fun remove(providerId: String, credentialId: String) = withContext(Dispatchers.IO) {
        secureStore.clear(providerId, credentialId)
        index.remove(providerId, credentialId)
    }
}

enum class ProviderFailure {
    INVALID_CREDENTIAL,
    RATE_LIMITED,
    TRANSIENT_SERVER_ERROR,
    NETWORK_ERROR,
    QUOTA_OR_BILLING,
    CONTENT_POLICY_OR_ACCOUNT_RESTRICTION,
    UNKNOWN
}

/** Rotates only between user-authorized credentials; respects provider limits and refusals. */
class ApiKeyRotationManager(
    private val index: ProviderCredentialIndex,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val baseBackoffMillis: Long = 2_000L,
    private val maxBackoffMillis: Long = 60_000L
) {
    init {
        require(baseBackoffMillis > 0L)
        require(maxBackoffMillis >= baseBackoffMillis)
    }

    suspend fun acquire(providerId: String): ProviderCredential? {
        require(providerId.isNotBlank())
        val now = nowMillis()
        if (index.providerCooldownUntil(providerId) > now) return null
        val selected = index.list(providerId)
            .asSequence()
            .filter { it.providerId == providerId && it.enabled }
            .sortedWith(compareBy<ProviderCredential> { it.lastUsedAtMillis }.thenBy { it.credentialId })
            .firstOrNull() ?: return null
        val used = selected.copy(lastUsedAtMillis = now, consecutiveTransientFailures = 0)
        index.update(used)
        return used
    }

    suspend fun reportSuccess(credential: ProviderCredential) {
        index.update(credential.copy(consecutiveTransientFailures = 0))
    }

    suspend fun reportFailure(
        credential: ProviderCredential,
        failure: ProviderFailure,
        retryAfterMillis: Long? = null
    ) {
        val now = nowMillis()
        when (failure) {
            ProviderFailure.INVALID_CREDENTIAL -> index.update(credential.copy(enabled = false))
            ProviderFailure.RATE_LIMITED -> {
                val delay = (retryAfterMillis ?: DEFAULT_RATE_LIMIT_COOLDOWN)
                    .coerceIn(1_000L, MAX_RATE_LIMIT_COOLDOWN)
                index.setProviderCooldownUntil(credential.providerId, now + delay)
            }
            ProviderFailure.TRANSIENT_SERVER_ERROR,
            ProviderFailure.NETWORK_ERROR -> {
                val failures = (credential.consecutiveTransientFailures + 1).coerceAtMost(16)
                val multiplier = 1L shl (failures - 1)
                val delay = (baseBackoffMillis * multiplier).coerceAtMost(maxBackoffMillis)
                index.update(credential.copy(consecutiveTransientFailures = failures))
                index.setProviderCooldownUntil(credential.providerId, now + delay)
            }
            ProviderFailure.QUOTA_OR_BILLING,
            ProviderFailure.CONTENT_POLICY_OR_ACCOUNT_RESTRICTION,
            ProviderFailure.UNKNOWN -> Unit
        }
    }

    private companion object {
        const val DEFAULT_RATE_LIMIT_COOLDOWN = 60_000L
        const val MAX_RATE_LIMIT_COOLDOWN = 15 * 60_000L
    }
}
