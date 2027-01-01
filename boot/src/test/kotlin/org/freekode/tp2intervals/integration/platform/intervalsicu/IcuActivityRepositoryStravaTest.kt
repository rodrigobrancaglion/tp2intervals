package org.freekode.tp2intervals.integration.platform.intervalsicu

import org.freekode.tp2intervals.domain.ActivityType
import org.freekode.tp2intervals.domain.Platform
import org.freekode.tp2intervals.domain.TrainingType
import org.freekode.tp2intervals.domain.activity.Activity
import org.freekode.tp2intervals.domain.activity.ActivityMetrics
import org.freekode.tp2intervals.integration.platform.intervalsicu.activity.ByteArrayMultipartFile
import org.freekode.tp2intervals.integration.platform.intervalsicu.activity.IcuActivityApiClient
import org.freekode.tp2intervals.integration.platform.intervalsicu.activity.IcuActivityRepository
import org.freekode.tp2intervals.integration.platform.intervalsicu.activity.dto.IcuActivity
import org.freekode.tp2intervals.integration.platform.intervalsicu.activity.dto.IcuActivityResponse
import org.freekode.tp2intervals.integration.platform.intervalsicu.activity.dto.IcuActivityUpdateDTO
import org.freekode.tp2intervals.integration.platform.intervalsicu.activity.dto.IcuManualActivityRequestDTO
import org.freekode.tp2intervals.integration.platform.intervalsicu.configuration.IcuConfigurationRepository
import org.freekode.tp2intervals.integration.platform.intervalsicu.configuration.dto.IcuConfigurationDTO
import org.freekode.tp2intervals.integration.platform.intervalsicu.workout.IcuWorkoutRepository
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.*
import org.springframework.web.multipart.MultipartFile
import java.time.LocalDateTime
import java.util.*

class IcuActivityRepositoryStravaTest {

    private lateinit var apiClient: IcuActivityApiClient
    private lateinit var configRepo: IcuConfigurationRepository
    private lateinit var workoutRepo: IcuWorkoutRepository
    private lateinit var repository: IcuActivityRepository

    @BeforeEach
    fun setUp() {
        apiClient = mock(IcuActivityApiClient::class.java)
        configRepo = mock(IcuConfigurationRepository::class.java)
        workoutRepo = mock(IcuWorkoutRepository::class.java)
        `when`(configRepo.getConfiguration()).thenReturn(IcuConfigurationDTO("api-key", "i12345", 1f, 1f, 1f))
        repository = IcuActivityRepository(apiClient, configRepo, workoutRepo)
    }

    private fun <T> eqNonNull(value: T): T {
        eq(value)
        return value
    }

    private fun anyMultipart(): MultipartFile {
        any(MultipartFile::class.java)
        return ByteArrayMultipartFile(byteArrayOf(), "dummy.fit")
    }

    private fun anyManualRequest(): IcuManualActivityRequestDTO {
        any(IcuManualActivityRequestDTO::class.java)
        return IcuManualActivityRequestDTO(start_date_local = "", type = "Other", name = "")
    }

    private fun anyUpdateRequest(): IcuActivityUpdateDTO {
        any(IcuActivityUpdateDTO::class.java)
        return IcuActivityUpdateDTO()
    }

    @Test
    fun `should upload FIT and update metadata for Strava activity with resource`() {
        val fitBase64 = Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3))
        val activity = Activity(
            workoutId = 999L,
            startedAt = LocalDateTime.of(2026, 2, 10, 8, 0),
            type = TrainingType.GRAVEL_BIKE,
            title = "Morning Gravel",
            description = "Nice ride",
            resource = fitBase64,
            fileName = "999.fit",
            rpe = 7,
            feel = null,
            sourcePlatform = Platform.STRAVA,
            externalId = "strava_999",
            sportType = "GravelRide",
            metrics = ActivityMetrics(trainer = false, commute = false),
        )

        `when`(apiClient.getActivities(eqNonNull("i12345"), anyString(), anyString())).thenReturn(emptyList())
        `when`(
            apiClient.createActivityFromFile(
                eqNonNull("i12345"),
                eq("Morning Gravel"),
                eq("Nice ride"),
                eq("strava_999"),
                anyMultipart()
            )
        ).thenReturn(IcuActivityResponse("i12345", "icu_act_1"))

        repository.saveActivities(listOf(activity), listOf(ActivityType.ACTIVITY, ActivityType.RPE))

        verify(apiClient, times(1)).createActivityFromFile(
            eqNonNull("i12345"),
            eq("Morning Gravel"),
            eq("Nice ride"),
            eq("strava_999"),
            anyMultipart()
        )
        verify(apiClient, times(1)).updateActivityFields(
            eqNonNull("icu_act_1"),
            eqNonNull(
                IcuActivityUpdateDTO(
                    name = "Morning Gravel",
                    description = "Nice ride",
                    type = "GravelRide",
                    trainer = false,
                    commute = false,
                    icu_rpe = 7,
                    external_id = "strava_999",
                )
            )
        )
        verifyNoInteractions(workoutRepo)
    }

    @Test
    fun `should create manual JSON activity for Strava activity without FIT resource`() {
        val activity = Activity(
            workoutId = 888L,
            startedAt = LocalDateTime.of(2026, 2, 11, 18, 0),
            type = TrainingType.STRENGTH,
            title = "Gym Session",
            description = "Upper body",
            resource = null,
            fileName = null,
            rpe = 8,
            feel = null,
            sourcePlatform = Platform.STRAVA,
            externalId = "strava_888",
            sportType = "WeightTraining",
            metrics = ActivityMetrics(
                movingTimeSeconds = 3600,
                elapsedTimeSeconds = 3700,
                averageHeartrate = 118.0,
                maxHeartrate = 152,
                calories = 340,
            ),
        )

        val expectedRequest = IcuManualActivityRequestDTO(
            start_date_local = "2026-02-11T18:00:00",
            type = "WeightTraining",
            name = "Gym Session",
            description = "Upper body",
            moving_time = 3600,
            elapsed_time = 3700,
            average_heartrate = 118.0,
            max_heartrate = 152,
            calories = 340,
            icu_rpe = null,
            external_id = "strava_888",
        )

        `when`(apiClient.getActivities(eqNonNull("i12345"), anyString(), anyString())).thenReturn(emptyList())
        `when`(apiClient.createManualActivity(eqNonNull("i12345"), eqNonNull(expectedRequest)))
            .thenReturn(IcuActivityResponse("i12345", "icu_act_2"))

        val saved = repository.saveActivities(listOf(activity), listOf(ActivityType.ACTIVITY))
        org.junit.jupiter.api.Assertions.assertEquals(1, saved)

        verify(apiClient, times(1)).createManualActivity(eqNonNull("i12345"), eqNonNull(expectedRequest))
    }

    @Test
    fun `should skip duplicate Strava activity already existing in ICU`() {
        val activity = Activity(
            workoutId = 777L,
            startedAt = LocalDateTime.of(2026, 2, 12, 9, 0),
            type = TrainingType.RUN,
            title = "Tempo Run",
            description = null,
            resource = null,
            fileName = null,
            rpe = null,
            feel = null,
            sourcePlatform = Platform.STRAVA,
            externalId = "strava_777",
            sportType = "Run",
        )

        val existing = IcuActivity(
            id = "icu_existing",
            paired_event_id = null,
            name = "Tempo Run",
            description = null,
            start_date_local = LocalDateTime.of(2026, 2, 12, 9, 0),
            type = "Run",
            moving_time = 1800,
            icu_training_load = 50,
            icu_rpe = null,
            feel = null,
            external_id = "strava_777",
        )

        `when`(apiClient.getActivities(eqNonNull("i12345"), anyString(), anyString())).thenReturn(listOf(existing))

        val saved = repository.saveActivities(listOf(activity), listOf(ActivityType.ACTIVITY))
        org.junit.jupiter.api.Assertions.assertEquals(0, saved)

        verify(apiClient, never()).createManualActivity(anyString(), anyManualRequest())
        verify(apiClient, never()).createActivityFromFile(anyString(), any(), any(), any(), anyMultipart())
        verify(apiClient, never()).updateActivityFields(anyString(), anyUpdateRequest())
    }
}
