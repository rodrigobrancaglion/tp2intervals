package org.freekode.tp2intervals.integration.platform.trainingpeaks.configuration

import org.freekode.tp2intervals.integration.PlatformException
import org.freekode.tp2intervals.integration.platform.trainingpeaks.token.TPTokenApiClient
import org.freekode.tp2intervals.integration.platform.trainingpeaks.token.dto.TPUserTokenDTO
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

class TrainingPeaksConnectionTestTest {
    private val tokenApi = mock(TPTokenApiClient::class.java)
    private val userApi = mock(TrainingPeaksConnectionTestApiClient::class.java)
    private val test = TrainingPeaksConnectionTest(tokenApi, userApi)

    @Test
    fun `uses supplied cookie to retrieve the account name`() {
        `when`(tokenApi.getToken("Production_tpAuth=test")).thenReturn(TPUserTokenDTO("token"))
        `when`(userApi.getUser("Bearer token")).thenReturn(mapOf("user" to mapOf("userName" to "account")))
        assertEquals("account", test.testConnection("Production_tpAuth=test").username)
        verify(tokenApi).getToken("Production_tpAuth=test")
    }

    @Test
    fun `rejects missing token and missing account name`() {
        `when`(tokenApi.getToken("invalid")).thenReturn(TPUserTokenDTO(null))
        `when`(tokenApi.getToken("unnamed")).thenReturn(TPUserTokenDTO("token"))
        `when`(userApi.getUser("Bearer token")).thenReturn(mapOf("user" to mapOf("fullName" to "Not a username")))
        assertThrows(PlatformException::class.java) { test.testConnection("") }
        assertThrows(PlatformException::class.java) { test.testConnection("invalid") }
        assertThrows(PlatformException::class.java) { test.testConnection("unnamed") }
    }
}
