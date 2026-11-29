package com.waffil.app.core.security

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiKeyRotationManagerTest {
    @Test
    fun invalidCredentialIsQuarantinedAndNextAuthorizedCredentialIsSelected() = runBlocking {
        val index = FakeCredentialIndex(
            credentials = listOf(
                ProviderCredential("key-a", "gemini"),
                ProviderCredential("key-b", "gemini")
            )
        )
        val manager = ApiKeyRotationManager(index, nowMillis = { 10_000L })

        val first = manager.acquire("gemini")!!
        manager.reportFailure(first, ProviderFailure.INVALID_CREDENTIAL)

        val second = manager.acquire("gemini")
        assertEquals("key-b", second?.credentialId)
        assertFalse(index.credentials.single { it.credentialId == "key-a" }.enabled)
    }

    @Test
    fun rateLimitAppliesProviderCooldownInsteadOfSwitchingKeys() = runBlocking {
        val index = FakeCredentialIndex(
            credentials = listOf(
                ProviderCredential("key-a", "gemini"),
                ProviderCredential("key-b", "gemini")
            )
        )
        val manager = ApiKeyRotationManager(index, nowMillis = { 20_000L })
        val first = manager.acquire("gemini")!!

        manager.reportFailure(first, ProviderFailure.RATE_LIMITED, retryAfterMillis = 30_000L)

        assertNull(manager.acquire("gemini"))
        assertTrue(index.credentials.all { it.enabled })
        assertEquals(50_000L, index.cooldowns["gemini"])
    }

    @Test
    fun policyAndBillingFailuresNeverDisableOrRotateCredentials() = runBlocking {
        val index = FakeCredentialIndex(credentials = listOf(ProviderCredential("key-a", "gemini")))
        val manager = ApiKeyRotationManager(index, nowMillis = { 1_000L })
        val credential = manager.acquire("gemini")!!

        manager.reportFailure(credential, ProviderFailure.CONTENT_POLICY_OR_ACCOUNT_RESTRICTION)
        manager.reportFailure(credential, ProviderFailure.QUOTA_OR_BILLING)

        assertTrue(index.credentials.single().enabled)
        assertEquals(0L, index.cooldowns["gemini"] ?: 0L)
    }

    @Test
    fun transientFailuresUseBoundedExponentialBackoff() = runBlocking {
        val index = FakeCredentialIndex(credentials = listOf(ProviderCredential("key-a", "gemini")))
        val manager = ApiKeyRotationManager(
            index = index,
            nowMillis = { 5_000L },
            baseBackoffMillis = 2_000L,
            maxBackoffMillis = 8_000L
        )
        val credential = manager.acquire("gemini")!!

        manager.reportFailure(credential, ProviderFailure.TRANSIENT_SERVER_ERROR)

        assertEquals(7_000L, index.cooldowns["gemini"])
        assertEquals(1, index.credentials.single().consecutiveTransientFailures)
    }

    private class FakeCredentialIndex(
        var credentials: List<ProviderCredential>,
        val cooldowns: MutableMap<String, Long> = mutableMapOf()
    ) : ProviderCredentialIndex {
        override suspend fun add(credential: ProviderCredential) {
            credentials = credentials.filterNot { it.credentialId == credential.credentialId } + credential
        }

        override suspend fun list(providerId: String): List<ProviderCredential> =
            credentials.filter { it.providerId == providerId }

        override suspend fun update(credential: ProviderCredential) {
            credentials = credentials.map {
                if (it.providerId == credential.providerId && it.credentialId == credential.credentialId) credential else it
            }
        }

        override suspend fun remove(providerId: String, credentialId: String) {
            credentials = credentials.filterNot { it.providerId == providerId && it.credentialId == credentialId }
        }

        override suspend fun providerCooldownUntil(providerId: String): Long = cooldowns[providerId] ?: 0L

        override suspend fun setProviderCooldownUntil(providerId: String, untilMillis: Long) {
            cooldowns[providerId] = untilMillis
        }
    }
}
