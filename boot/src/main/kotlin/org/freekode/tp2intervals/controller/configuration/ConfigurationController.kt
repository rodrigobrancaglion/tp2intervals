package org.freekode.tp2intervals.controller.configuration

import org.freekode.tp2intervals.config.log.AppLogger
import org.freekode.tp2intervals.domain.Platform
import org.freekode.tp2intervals.domain.workout.structure.StepModifier
import org.freekode.tp2intervals.dto.ErrorResponse
import org.freekode.tp2intervals.dto.confguration.ConfigurationResponse
import org.freekode.tp2intervals.dto.confguration.UpdateConfigurationRequest
import org.freekode.tp2intervals.integration.platform.intervalsicu.configuration.IcuConfigurationRepository
import org.freekode.tp2intervals.integration.platform.trainerroad.configuration.TrainerRoadConfigurationRepository
import org.freekode.tp2intervals.integration.platform.trainingpeaks.configuration.TrainingPeaksConnectionTest
import org.freekode.tp2intervals.service.ConfigurationService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
class ConfigurationController(
    private val configurationService: ConfigurationService,
    private val trainerRoadConfigurationRepository: TrainerRoadConfigurationRepository,
    private val trainingPeaksConnectionTest: TrainingPeaksConnectionTest,
    private val icuConfigurationRepository: IcuConfigurationRepository,
) {
     private val logger = AppLogger.get(this.javaClass)

    @GetMapping("/api/configuration")
    fun getConfigurations(): ConfigurationResponse {
        logger.debugL3In("Received request for getting all configurations")
        val configurations = configurationService.getConfigurations()
        return ConfigurationResponse(configurations.configMap)
    }

    @PutMapping("/api/configuration")
    fun updateConfiguration(@RequestBody requestDTO: UpdateConfigurationRequest): ResponseEntity<ErrorResponse> {
        logger.debugL3In("Received request for updating configuration: {}", requestDTO)
        val errors = configurationService.updateConfiguration(UpdateConfigurationRequest(requestDTO.config))
        if (errors.isNotEmpty()) {
            return ResponseEntity.badRequest().body(ErrorResponse(errors.joinToString()))
        }
        return ResponseEntity.ok().build()
    }

    @GetMapping("/api/configuration/intervals-step-modifiers")
    fun getIntervalsStepModifiers(): List<StepModifier> {
        return StepModifier.entries
    }

    @GetMapping("/api/configuration/platform")
    fun getAllPlatformInfo() =
        configurationService.platformInfo()

    @PostMapping("/api/configuration/trainer-road/test")
    fun testTrainerRoad(@RequestBody request: ConnectionTestRequest) =
        trainerRoadConfigurationRepository.testConnection(request.authCookie)

    @PostMapping("/api/configuration/training-peaks/test")
    fun testTrainingPeaks(@RequestBody request: ConnectionTestRequest) =
        trainingPeaksConnectionTest.testConnection(request.authCookie)

    @PostMapping("/api/configuration/intervals/test")
    fun testIntervals(@RequestBody request: IntervalsConnectionTestRequest) =
        icuConfigurationRepository.testConnection(request.apiKey, request.athleteId)

    @GetMapping("/api/configuration/{platform}")
    fun getConfigurations(@PathVariable platform: Platform) =
        configurationService.platformInfo(platform)

    @PostMapping("/api/configuration/wahoo/auth")
    fun exchangeWahooCode(@RequestParam code: String, @RequestParam redirectUri: String): ResponseEntity<Any> {
        return try {
            configurationService.exchangeWahooCode(code, redirectUri)
            val configurations = configurationService.getConfigurations()
            ResponseEntity.ok().body(ConfigurationResponse(configurations.configMap))
        } catch (e: Exception) {
            ResponseEntity.badRequest().body(ErrorResponse(e.message))
        }

    }
}

data class ConnectionTestRequest(val authCookie: String)
data class IntervalsConnectionTestRequest(val apiKey: String, val athleteId: String)
