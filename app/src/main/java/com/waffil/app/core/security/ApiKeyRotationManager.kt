package com.waffil.app.core.security

/**
 * Metadata only. The secret itself must remain in SecureApiKeyStore and must never be
 * returned by this index or written to logs.
 */
data class ProviderCredential(
    val credentialId: String,
    val providerId: String,
    val enabled: Boolean = true,
    val lastUsedAtMillis: Long = 0L,
    val consecutiveTransientFailures: Int = 0
)

interface ProviderCredentialIndex {
    suspend fun list(providerId: String): List<ProviderCredential>
    suspend fun update(credential: ProviderCredential)
    suspend fun providerCooldownUntil(providerId: String): Long
    suspend fun setProviderCooldownUntil(providerId: String, untilMillis: Long)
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

/**
 * Selects only credentials explicitly registered by the user.
 *
 * Rotation is intentionally narrow:
 * - invalid credentials are quarantined, then another authorized credential may be used;
 * - 429 applies a provider-wide cooldown (no key hopping to bypass rate limits);
 * - quota/billing and policy/account refusals never trigger credential rotation.
 */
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

        index.update(selected.copy(lastUsedAtMillis = now, consecutiveTransientFailures = 0))
        return selected.copy(lastUsedAtMillis = now, consecutiveTransientFailures = 0)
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
            ProviderFailure.INVALID_CREDENTIAL -> {
                index.update(credential.copy(enabled = false))
            }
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
