package org.freekode.tp2intervals.service

import org.freekode.tp2intervals.domain.ActivityType
import org.freekode.tp2intervals.domain.Platform
import org.freekode.tp2intervals.domain.activity.Activity
import org.freekode.tp2intervals.dto.CopyC2CRequest
import org.freekode.tp2intervals.integration.provider.activity.IActivityRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.*
import java.time.LocalDate
import java.time.LocalDateTime

class ActivityServiceTest {

    private lateinit var rouvyRepo: IActivityRepository
    private lateinit var tpRepo: IActivityRepository
    private lateinit var stravaRepo: IActivityRepository
    private lateinit var icuRepo: IActivityRepository
    private lateinit var activityService: ActivityService

    private val startDate = LocalDate.of(2026, 1, 1)
    private val endDate = LocalDate.of(2026, 1, 7)

    @BeforeEach
    fun setUp() {
        rouvyRepo = mock(IActivityRepository::class.java).apply {
            `when`(platform()).thenReturn(Platform.ROUVY)
        }
        tpRepo = mock(IActivityRepository::class.java).apply {
            `when`(platform()).thenReturn(Platform.TRAINING_PEAKS)
        }
        stravaRepo = mock(IActivityRepository::class.java).apply {
            `when`(platform()).thenReturn(Platform.STRAVA)
        }
        icuRepo = mock(IActivityRepository::class.java).apply {
            `when`(platform()).thenReturn(Platform.INTERVALS)
        }

        activityService = ActivityService(listOf(rouvyRepo, tpRepo, stravaRepo, icuRepo))
    }

    @Test
    fun `should sync activities to multiple target platforms fetching from source only once`() {
        val testActivity = Activity(
            workoutId = 12345L,
            startedAt = LocalDateTime.now(),
            type = null,
            title = "Rouvy Ride",
            description = "Test Description",
            resource = "mockFitBase64",
            fileName = "12345.fit",
            rpe = null,
            feel = null
        )

        `when`(rouvyRepo.getActivities(startDate, endDate)).thenReturn(listOf(testActivity))
        `when`(tpRepo.saveActivities(listOf(testActivity), listOf(ActivityType.ACTIVITY))).thenReturn(1)
        `when`(stravaRepo.saveActivities(listOf(testActivity), listOf(ActivityType.ACTIVITY))).thenReturn(1)
        `when`(icuRepo.saveActivities(listOf(testActivity), listOf(ActivityType.ACTIVITY))).thenReturn(1)

        val request = CopyC2CRequest(
            startDate = startDate,
            endDate = endDate,
            types = listOf(ActivityType.ACTIVITY),
            skipSynced = false,
            sourcePlatform = Platform.ROUVY,
            targetPlatforms = listOf(Platform.TRAINING_PEAKS, Platform.STRAVA, Platform.INTERVALS)
        )

        val response = activityService.syncActivities(request)

        assertEquals(1, response.copied)
        assertEquals(1, response.filteredOut)
        assertEquals(startDate, response.startDate)
        assertEquals(endDate, response.endDate)

        // Source must be queried exactly once
        verify(rouvyRepo, times(1)).getActivities(startDate, endDate)

        // Each target repository must have received the save call
        verify(tpRepo, times(1)).saveActivities(listOf(testActivity), listOf(ActivityType.ACTIVITY))
        verify(stravaRepo, times(1)).saveActivities(listOf(testActivity), listOf(ActivityType.ACTIVITY))
        verify(icuRepo, times(1)).saveActivities(listOf(testActivity), listOf(ActivityType.ACTIVITY))
    }

    @Test
    fun `should support backward compatibility with single targetPlatform`() {
        val testActivity = Activity(
            workoutId = 12345L,
            startedAt = LocalDateTime.now(),
            type = null,
            title = "Rouvy Ride",
            description = null,
            resource = "mockFitBase64",
            fileName = "12345.fit",
            rpe = null,
            feel = null
        )

        `when`(rouvyRepo.getActivities(startDate, endDate)).thenReturn(listOf(testActivity))
        `when`(stravaRepo.saveActivities(listOf(testActivity), listOf(ActivityType.ACTIVITY))).thenReturn(1)

        val request = CopyC2CRequest(
            startDate = startDate,
            endDate = endDate,
            types = listOf(ActivityType.ACTIVITY),
            skipSynced = false,
            sourcePlatform = Platform.ROUVY,
            targetPlatform = Platform.STRAVA
        )

        val response = activityService.syncActivities(request)

        assertEquals(1, response.copied)
        verify(rouvyRepo, times(1)).getActivities(startDate, endDate)
        verify(stravaRepo, times(1)).saveActivities(listOf(testActivity), listOf(ActivityType.ACTIVITY))
        verify(tpRepo, never()).saveActivities(anyList(), anyList())
        verify(icuRepo, never()).saveActivities(anyList(), anyList())
    }

    @Test
    fun `should throw exception if no target platforms provided`() {
        val request = CopyC2CRequest(
            startDate = startDate,
            endDate = endDate,
            types = listOf(ActivityType.ACTIVITY),
            skipSynced = false,
            sourcePlatform = Platform.ROUVY
        )

        assertThrows(IllegalArgumentException::class.java) {
            activityService.syncActivities(request)
        }
    }

    @Test
    fun `should pass sportTypes filter when syncing from Strava`() {
        val testActivity = Activity(
            workoutId = 555L,
            startedAt = LocalDateTime.now(),
            type = null,
            title = "Strava Gravel",
            description = "Desc",
            resource = null,
            fileName = null,
            rpe = null,
            feel = null,
            sourcePlatform = Platform.STRAVA,
            externalId = "strava_555",
            sportType = "GravelRide",
        )
        val sportTypes = listOf("GravelRide", "Run")

        `when`(stravaRepo.getActivities(startDate, endDate, sportTypes)).thenReturn(listOf(testActivity))
        `when`(icuRepo.saveActivities(listOf(testActivity), listOf(ActivityType.ACTIVITY))).thenReturn(1)

        val request = CopyC2CRequest(
            startDate = startDate,
            endDate = endDate,
            types = listOf(ActivityType.ACTIVITY),
            skipSynced = false,
            sourcePlatform = Platform.STRAVA,
            targetPlatform = Platform.INTERVALS,
            sportTypes = sportTypes,
        )

        val response = activityService.syncActivities(request)

        assertEquals(1, response.copied)
        verify(stravaRepo, times(1)).getActivities(startDate, endDate, sportTypes)
        verify(icuRepo, times(1)).saveActivities(listOf(testActivity), listOf(ActivityType.ACTIVITY))
    }

    @Test
    fun `should sync activities from Strava to TrainingPeaks with sportTypes filter`() {
        val testActivity = Activity(
            workoutId = 556L,
            startedAt = LocalDateTime.now(),
            type = null,
            title = "Strava Ride",
            description = "Desc",
            resource = "mockFitBase64",
            fileName = "556.fit",
            rpe = 6,
            feel = null,
            sourcePlatform = Platform.STRAVA,
            externalId = "strava_556",
            sportType = "Ride",
        )
        val sportTypes = listOf("Ride")

        `when`(stravaRepo.getActivities(startDate, endDate, sportTypes)).thenReturn(listOf(testActivity))
        `when`(tpRepo.saveActivities(listOf(testActivity), listOf(ActivityType.ACTIVITY, ActivityType.RPE))).thenReturn(1)

        val request = CopyC2CRequest(
            startDate = startDate,
            endDate = endDate,
            types = listOf(ActivityType.ACTIVITY, ActivityType.RPE),
            skipSynced = false,
            sourcePlatform = Platform.STRAVA,
            targetPlatform = Platform.TRAINING_PEAKS,
            sportTypes = sportTypes,
        )

        val response = activityService.syncActivities(request)

        assertEquals(1, response.copied)
        verify(stravaRepo, times(1)).getActivities(startDate, endDate, sportTypes)
        verify(tpRepo, times(1)).saveActivities(listOf(testActivity), listOf(ActivityType.ACTIVITY, ActivityType.RPE))
        verify(icuRepo, never()).saveActivities(anyList(), anyList())
    }

    @Test
    fun `should report zero copied when target repository skips duplicate activity`() {
        val testActivity = Activity(
            workoutId = 557L,
            startedAt = LocalDateTime.now(),
            type = null,
            title = "Leg+ Day",
            description = null,
            resource = null,
            fileName = null,
            rpe = null,
            feel = null,
            sourcePlatform = Platform.STRAVA,
            externalId = "strava_557",
            sportType = "WeightTraining",
        )
        val sportTypes = listOf("WeightTraining")

        `when`(stravaRepo.getActivities(startDate, endDate, sportTypes)).thenReturn(listOf(testActivity))
        `when`(tpRepo.saveActivities(listOf(testActivity), listOf(ActivityType.ACTIVITY))).thenReturn(0)

        val request = CopyC2CRequest(
            startDate = startDate,
            endDate = endDate,
            types = listOf(ActivityType.ACTIVITY),
            skipSynced = false,
            sourcePlatform = Platform.STRAVA,
            targetPlatforms = listOf(Platform.TRAINING_PEAKS),
            sportTypes = sportTypes,
        )

        val response = activityService.syncActivities(request)

        assertEquals(1, response.filteredOut)
        assertEquals(0, response.copied)
        assertEquals(mapOf("TRAINING_PEAKS" to 0), response.savedByPlatform)
    }
}
