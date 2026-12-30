package org.freekode.tp2intervals.integration.platform.trainerroad.configuration

import config.mock.ObjectMapperFactory
import org.freekode.tp2intervals.config.UserKeyGenerator
import org.freekode.tp2intervals.domain.config.AppConfiguration
import org.freekode.tp2intervals.dto.confguration.UpdateConfigurationRequest
import org.freekode.tp2intervals.integration.platform.trainerroad.TRApiClient
import org.freekode.tp2intervals.integration.platform.trainerroad.TRApiClientService
import org.freekode.tp2intervals.integration.platform.trainerroad.cookie.TRCookieApiClient
import org.freekode.tp2intervals.integration.platform.trainerroad.cookie.TRCookieRepository
import org.freekode.tp2intervals.integration.platform.trainerroad.member.TRUsernameRepository
import org.freekode.tp2intervals.integration.platform.trainerroad.member.TrainerRoadMemberApiClient
import org.freekode.tp2intervals.integration.platform.trainerroad.member.dto.TrainerRoadMemberDTO
import org.freekode.tp2intervals.integration.platform.trainerroad.workout.dto.TRWorkoutResponseDTO
import org.freekode.tp2intervals.integration.provider.configuration.IConfigurationRepository
import org.freekode.tp2intervals.utils.UserContextHolder
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.cache.annotation.EnableCaching
import org.springframework.cache.concurrent.ConcurrentMapCacheManager
import org.springframework.context.annotation.AnnotationConfigApplicationContext
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.util.ResourceUtils

@Configuration(proxyBeanMethods = false)
@EnableCaching(proxyTargetClass = true)
class TrainerRoadCacheTestConfiguration {
    @Bean fun cacheManager() = ConcurrentMapCacheManager()
    @Bean fun userKeyGenerator() = UserKeyGenerator()
    @Bean fun trainerRoadCacheKeyGenerator(userKeyGenerator: UserKeyGenerator) =
        TrainerRoadCacheKeyGenerator(userKeyGenerator)
    @Bean fun configurationStore() = mock(IConfigurationRepository::class.java)
    @Bean fun validationApi() = mock(TrainerRoadValidationApiClient::class.java)
    @Bean fun memberApi() = mock(TrainerRoadMemberApiClient::class.java)
    @Bean fun cookieApi() = mock(TRCookieApiClient::class.java)
    @Bean fun workoutApi() = mock(TRApiClient::class.java)
    @Bean fun trainerRoadConfigurationRepository(
        store: IConfigurationRepository,
        validation: TrainerRoadValidationApiClient,
        caches: ConcurrentMapCacheManager,
        keys: TrainerRoadCacheKeyGenerator,
    ) = TrainerRoadConfigurationRepository(store, validation, caches, keys)
    @Bean fun usernames(api: TrainerRoadMemberApiClient) = TRUsernameRepository(api)
    @Bean fun cookies(api: TRCookieApiClient, config: TrainerRoadConfigurationRepository) = TRCookieRepository(api, config)
    @Bean fun workouts(api: TRApiClient, config: TrainerRoadConfigurationRepository) = TRApiClientService(api, config)
}

class TrainerRoadCacheIsolationTest {
    @Test
    fun `configuration changes invalidate only the current users caches`() {
        AnnotationConfigApplicationContext(TrainerRoadCacheTestConfiguration::class.java).use { context ->
            val store = context.getBean(IConfigurationRepository::class.java)
            val validation = context.getBean(TrainerRoadValidationApiClient::class.java)
            val memberApi = context.getBean(TrainerRoadMemberApiClient::class.java)
            val workoutApi = context.getBean(TRApiClient::class.java)
            val config = context.getBean(TrainerRoadConfigurationRepository::class.java)
            val usernames = context.getBean(TRUsernameRepository::class.java)
            val cookies = context.getBean(TRCookieRepository::class.java)
            val workouts = context.getBean(TRApiClientService::class.java)
            val values = mutableMapOf(
                "alice" to mapOf("trainer-road.auth-cookie" to "alice-cookie", "trainer-road.remove-html-tags" to "false"),
                "bob" to mapOf("trainer-road.auth-cookie" to "bob-cookie", "trainer-road.remove-html-tags" to "false"),
            )
            `when`(store.getConfigurationByPrefix("trainer-road")).thenAnswer {
                AppConfiguration(values.getValue(UserContextHolder.username))
            }
            `when`(validation.getMember("alice-cookie")).thenReturn(TrainerRoadMemberDTO(1, "alice"))
            `when`(validation.getMember("alice-new-cookie")).thenReturn(TrainerRoadMemberDTO(1, "alice"))
            `when`(memberApi.getMember()).thenAnswer { TrainerRoadMemberDTO(1, UserContextHolder.username) }
            val details = ObjectMapperFactory.objectMapper().readValue(
                ResourceUtils.getFile("classpath:tr-workoutsdetails-simple.json"),
                TRWorkoutResponseDTO::class.java,
            )
            `when`(workoutApi.getWorkout("5460")).thenReturn(details)

            fun readCaches(user: String, expectedCookie: String = "$user-cookie") {
                UserContextHolder.username = user
                assertEquals(user, usernames.getUsername())
                assertEquals(1L, usernames.getMemberId())
                assertEquals(expectedCookie, cookies.getCookies())
                workouts.getWorkout("5460")
            }

            try {
                readCaches("alice")
                readCaches("bob")
                readCaches("alice")
                readCaches("bob")
                verify(memberApi, times(4)).getMember()
                verify(workoutApi, times(2)).getWorkout("5460")

                UserContextHolder.username = "alice"
                config.updateConfig(UpdateConfigurationRequest(values.getValue("alice")))
                readCaches("alice")
                verify(memberApi, times(4)).getMember()
                verify(workoutApi, times(2)).getWorkout("5460")

                val changed = mapOf("trainer-road.auth-cookie" to "alice-new-cookie", "trainer-road.remove-html-tags" to "true")
                config.updateConfig(UpdateConfigurationRequest(changed))
                values["alice"] = values.getValue("alice") + changed
                readCaches("alice", "alice-new-cookie")
                readCaches("bob")
                verify(memberApi, times(6)).getMember()
                verify(workoutApi, times(3)).getWorkout("5460")
            } finally {
                UserContextHolder.clear()
            }
        }
    }
}
