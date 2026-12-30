package org.freekode.tp2intervals.config

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import feign.Feign
import feign.Response
import org.freekode.tp2intervals.integration.platform.intervalsicu.athlete.IcuAthleteApiClient
import org.freekode.tp2intervals.integration.platform.trainerroad.configuration.TrainerRoadValidationApiClient
import org.freekode.tp2intervals.integration.platform.trainerroad.member.dto.TrainerRoadMemberDTO
import org.freekode.tp2intervals.integration.platform.trainingpeaks.configuration.TrainingPeaksConnectionTestApiClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.slf4j.LoggerFactory
import org.springframework.cloud.openfeign.support.SpringMvcContract
import org.springframework.web.bind.annotation.GetMapping
import java.nio.charset.StandardCharsets.UTF_8

interface OtherTestApiClient {
    @GetMapping("/user")
    fun getUser(): Map<String, Any>
}

class FeignLoggerTest {
    private val json = """{"user":{"email":"synthetic@example.test"}}"""

    private fun <T> client(type: Class<T>, decoded: Any): T =
        Feign.builder()
            .contract(SpringMvcContract())
            .client { request, _ ->
                Response.builder().request(request).status(200)
                    .headers(mapOf("Content-Type" to listOf("application/json")))
                    .body(json, UTF_8).build()
            }
            .decoder { response, _ ->
                assertEquals(json, response.body().asInputStream().bufferedReader().readText())
                decoded
            }
            .logger(FeignLogger())
            .logLevel(feign.Logger.Level.FULL)
            .target(type, "https://example.test")

    private fun captureLogs(name: String, block: (ListAppender<ILoggingEvent>) -> Unit) {
        val logger = LoggerFactory.getLogger(name) as Logger
        val previousLevel = logger.level
        val appender = ListAppender<ILoggingEvent>().apply { start() }
        logger.level = Level.INFO
        logger.addAppender(appender)
        try {
            block(appender)
        } finally {
            logger.detachAppender(appender)
            logger.level = previousLevel
            appender.stop()
        }
    }

    @Test
    fun `connection checks do not log profile responses and leave them readable`() {
        captureLogs("TrainingPeaksConnectionTestApiClient") { logs ->
            client(TrainingPeaksConnectionTestApiClient::class.java, mapOf("user" to emptyMap<String, String>()))
                .getUser("Bearer synthetic")
            assertTrue(logs.list.isEmpty())
        }
        captureLogs("TrainerRoadValidationApiClient") { logs ->
            client(TrainerRoadValidationApiClient::class.java, TrainerRoadMemberDTO(123, "synthetic"))
                .getMember("synthetic")
            assertTrue(logs.list.isEmpty())
        }
        captureLogs("IcuAthleteApiClient") { logs ->
            client(IcuAthleteApiClient::class.java, mapOf("name" to "synthetic"))
                .getAthlete("i123", "Basic synthetic")
            assertTrue(logs.list.isEmpty())
        }
    }

    @Test
    fun `unrelated methods still log normally`() {
        captureLogs("OtherTestApiClient") { logs ->
            client(OtherTestApiClient::class.java, mapOf("user" to "synthetic")).getUser()
            assertEquals(2, logs.list.size)
        }
    }
}
