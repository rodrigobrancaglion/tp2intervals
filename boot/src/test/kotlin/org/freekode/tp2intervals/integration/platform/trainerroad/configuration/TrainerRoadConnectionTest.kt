package org.freekode.tp2intervals.integration.platform.trainerroad.configuration

import org.freekode.tp2intervals.integration.PlatformException
import org.freekode.tp2intervals.config.UserKeyGenerator
import org.freekode.tp2intervals.integration.platform.trainerroad.member.dto.TrainerRoadMemberDTO
import org.freekode.tp2intervals.integration.provider.configuration.IConfigurationRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.cache.CacheManager

class TrainerRoadConnectionTest {
    private val api = mock(TrainerRoadValidationApiClient::class.java)
    private val repository = TrainerRoadConfigurationRepository(
        mock(IConfigurationRepository::class.java), api, mock(CacheManager::class.java),
        TrainerRoadCacheKeyGenerator(UserKeyGenerator()),
    )

    @Test
    fun `tests the supplied cookie without saving it and returns the account`() {
        `when`(api.getMember("SharedTrainerRoadAuth=test")).thenReturn(TrainerRoadMemberDTO(123, "test-account"))
        assertEquals("test-account", repository.testConnection("SharedTrainerRoadAuth=test").username)
        verify(api).getMember("SharedTrainerRoadAuth=test")
    }

    @Test
    fun `rejects invalid accounts and missing usernames`() {
        `when`(api.getMember("invalid")).thenReturn(TrainerRoadMemberDTO(-1, null))
        `when`(api.getMember("unnamed")).thenReturn(TrainerRoadMemberDTO(123, null))
        assertThrows(PlatformException::class.java) { repository.testConnection("") }
        assertThrows(PlatformException::class.java) { repository.testConnection("invalid") }
        assertThrows(PlatformException::class.java) { repository.testConnection("unnamed") }
    }
}
