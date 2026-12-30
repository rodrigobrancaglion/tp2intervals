package org.freekode.tp2intervals.integration.platform.intervalsicu.configuration

import org.freekode.tp2intervals.integration.PlatformException
import org.freekode.tp2intervals.integration.platform.intervalsicu.athlete.IcuAthleteApiClient
import org.freekode.tp2intervals.integration.provider.configuration.IConfigurationRepository
import org.freekode.tp2intervals.integration.utils.Auth
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.springframework.cache.CacheManager

class IcuConnectionTest {
    private val configuration = mock(IConfigurationRepository::class.java)
    private val api = mock(IcuAthleteApiClient::class.java)
    private val repository = IcuConfigurationRepository(configuration, api, mock(CacheManager::class.java))

    @Test
    fun `returns the athlete name using the supplied credentials without saving`() {
        `when`(api.getAthlete("i123", Auth.getAuthorizationHeader("key")))
            .thenReturn(mapOf("name" to "Test athlete"))
        assertEquals("Test athlete", repository.testConnection("key", "i123").username)
        verify(api).getAthlete("i123", Auth.getAuthorizationHeader("key"))
        verifyNoInteractions(configuration)
    }

    @Test
    fun `rejects missing credentials or athlete name`() {
        `when`(api.getAthlete("i123", Auth.getAuthorizationHeader("key"))).thenReturn(emptyMap())
        assertThrows(PlatformException::class.java) { repository.testConnection("", "i123") }
        assertThrows(PlatformException::class.java) { repository.testConnection("key", "") }
        assertThrows(PlatformException::class.java) { repository.testConnection("key", "i123") }
        verifyNoInteractions(configuration)
    }
}
