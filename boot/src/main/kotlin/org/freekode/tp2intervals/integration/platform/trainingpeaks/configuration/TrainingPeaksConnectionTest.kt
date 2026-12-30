package org.freekode.tp2intervals.integration.platform.trainingpeaks.configuration

import feign.FeignException
import org.freekode.tp2intervals.domain.Platform
import org.freekode.tp2intervals.integration.PlatformException
import org.freekode.tp2intervals.integration.platform.trainingpeaks.token.TPTokenApiClient
import org.slf4j.LoggerFactory
import org.springframework.cloud.openfeign.FeignClient
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Service
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestHeader

@FeignClient(
    value = "TrainingPeaksConnectionTestApiClient",
    url = "\${app.training-peaks.api-url}",
    dismiss404 = true,
    primary = false,
)
interface TrainingPeaksConnectionTestApiClient {
    @GetMapping("/users/v3/user")
    fun getUser(@RequestHeader(HttpHeaders.AUTHORIZATION) authorization: String): Map<String, Any>
}

@Service
class TrainingPeaksConnectionTest(
    private val tokenApi: TPTokenApiClient,
    private val userApi: TrainingPeaksConnectionTestApiClient,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun testConnection(authCookie: String): TrainingPeaksConnectionTestResponse {
        if (authCookie.isBlank()) {
            throw PlatformException(Platform.TRAINING_PEAKS, "Enter a TrainingPeaks authentication cookie")
        }
        try {
            val token = tokenApi.getToken(authCookie).accessToken?.takeIf { it.isNotBlank() }
                ?: throw PlatformException(Platform.TRAINING_PEAKS, "TrainingPeaks did not return an access token")
            val user = userApi.getUser("Bearer $token")["user"] as? Map<*, *>
            val username = (user?.get("userName") as? String)?.takeIf { it.isNotBlank() }
                ?: throw PlatformException(Platform.TRAINING_PEAKS, "TrainingPeaks did not return a username")
            return TrainingPeaksConnectionTestResponse(username)
        } catch (e: FeignException) {
            logger.warn("TrainingPeaks connection test failed with HTTP status {}", e.status())
            throw PlatformException(Platform.TRAINING_PEAKS, "Connection test failed (HTTP ${e.status()})")
        }
    }
}

data class TrainingPeaksConnectionTestResponse(val username: String)
