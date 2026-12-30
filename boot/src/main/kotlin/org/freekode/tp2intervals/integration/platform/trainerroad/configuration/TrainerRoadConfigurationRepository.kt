package org.freekode.tp2intervals.integration.platform.trainerroad.configuration

import feign.FeignException
import org.freekode.tp2intervals.domain.Platform
import org.freekode.tp2intervals.domain.config.PlatformInfo
import org.freekode.tp2intervals.domain.config.PlatformInfoRepository
import org.freekode.tp2intervals.dto.confguration.UpdateConfigurationRequest
import org.freekode.tp2intervals.integration.CatchFeignException
import org.freekode.tp2intervals.integration.PlatformException
import org.freekode.tp2intervals.integration.provider.configuration.IConfigurationRepository
import org.freekode.tp2intervals.integration.provider.configuration.IPlatformConfigurationRepository
import org.springframework.cache.CacheManager
import org.springframework.cache.annotation.CacheConfig
import org.springframework.cache.annotation.Cacheable
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

@Service
@CacheConfig(cacheNames = ["platformInfoCache"])
class TrainerRoadConfigurationRepository(
    private val iConfigurationRepository: IConfigurationRepository,
    private val trainerRoadValidationApiClient: TrainerRoadValidationApiClient,
    private val cacheManager: CacheManager,
    private val trainerRoadCacheKeyGenerator: TrainerRoadCacheKeyGenerator,
) : IPlatformConfigurationRepository, PlatformInfoRepository {
    private val logger = LoggerFactory.getLogger(javaClass)
    override fun platform() = Platform.TRAINER_ROAD

    @CatchFeignException(platform = Platform.TRAINER_ROAD)
    override fun updateConfig(request: UpdateConfigurationRequest) {
        cacheManager.getCache("platformInfoCache")?.evict(org.freekode.tp2intervals.utils.UserContextHolder.username + "-" + platform().key)
        val updatedConfig = request.getByPrefix(platform().key)
        if (updatedConfig.isEmpty()) {
            return
        }
        val currentConfig =
            iConfigurationRepository.getConfigurationByPrefix(platform().key)
        val newConfig = currentConfig.configMap + updatedConfig
        validateConfiguration(newConfig, true)
        iConfigurationRepository.updateConfig(UpdateConfigurationRequest(newConfig))
        if (newConfig != currentConfig.configMap) {
            trainerRoadCacheKeyGenerator.invalidateCurrentUser()
        }
    }

    fun testConnection(authCookie: String): TrainerRoadConnectionTestResponse {
        if (authCookie.isBlank()) {
            throw PlatformException(Platform.TRAINER_ROAD, "Enter a TrainerRoad authentication cookie")
        }
        val member = try {
            trainerRoadValidationApiClient.getMember(authCookie)
        } catch (e: FeignException) {
            logger.warn("TrainerRoad connection test failed with HTTP status {}", e.status())
            throw PlatformException(Platform.TRAINER_ROAD, "Connection test failed (HTTP ${e.status()})")
        }
        if (member == null || member.MemberId <= 0) {
            throw PlatformException(Platform.TRAINER_ROAD, "Access denied")
        }
        val username = member.Username?.takeIf { it.isNotBlank() }
            ?: throw PlatformException(Platform.TRAINER_ROAD, "TrainerRoad did not return a username")
        return TrainerRoadConnectionTestResponse(username)
    }

    @Cacheable(keyGenerator = "userKeyGenerator")
    override fun platformInfo(): PlatformInfo {
        val infoMap = mapOf(
            "isValid" to isValid(),
        )
        return PlatformInfo(infoMap)
    }

    fun getConfiguration(): TrainerRoadConfiguration {
        val config = iConfigurationRepository.getConfigurationByPrefix(platform().key)
        return TrainerRoadConfiguration(config)
    }

    private fun isValid(): Boolean {
        try {
            val currentConfig =
                iConfigurationRepository.getConfigurationByPrefix(platform().key)
            validateConfiguration(currentConfig.configMap, false)
            return true
        } catch (e: Exception) {
            return false
        }
    }

    private fun validateConfiguration(newConfig: Map<String, String?>, ignoreEmpty: Boolean) {
        val config = TrainerRoadConfiguration(newConfig)
        if (!config.canValidate() && ignoreEmpty) {
            return
        }
        val member = trainerRoadValidationApiClient.getMember(config.authCookie ?: "")
        if (member == null || member.MemberId == -1L) {
            throw PlatformException(Platform.TRAINER_ROAD, "Access Denied")
        }
    }
}
