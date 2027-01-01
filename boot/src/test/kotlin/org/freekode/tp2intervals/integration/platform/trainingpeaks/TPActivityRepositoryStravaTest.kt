package org.freekode.tp2intervals.integration.platform.trainingpeaks

import config.mock.ObjectMapperFactory
import org.freekode.tp2intervals.domain.ActivityType
import org.freekode.tp2intervals.domain.Platform
import org.freekode.tp2intervals.domain.TrainingType
import org.freekode.tp2intervals.domain.activity.Activity
import org.freekode.tp2intervals.domain.activity.ActivityMetrics
import org.freekode.tp2intervals.integration.platform.trainingpeaks.activity.TPActivityApiClient
import org.freekode.tp2intervals.integration.platform.trainingpeaks.activity.TPActivityRepository
import org.freekode.tp2intervals.integration.platform.trainingpeaks.activity.TPUploadRequest
import org.freekode.tp2intervals.integration.platform.trainingpeaks.user.TPUser
import org.freekode.tp2intervals.integration.platform.trainingpeaks.user.TPUserRepository
import org.freekode.tp2intervals.integration.platform.trainingpeaks.workout.TPAttachmentService
import org.freekode.tp2intervals.integration.platform.trainingpeaks.workout.TPToWorkoutConverter
import org.freekode.tp2intervals.integration.platform.trainingpeaks.workout.TPWorkoutApiClient
import org.freekode.tp2intervals.integration.platform.trainingpeaks.workout.dto.CreateTPWorkoutRequestDTO
import org.freekode.tp2intervals.integration.platform.trainingpeaks.workout.dto.TPWorkoutCalendarDTO
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.*
import org.springframework.http.ResponseEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.*

class TPActivityRepositoryStravaTest {

    private val objectMapper = ObjectMapperFactory.objectMapper()
    private lateinit var tpWorkoutApiClient: TPWorkoutApiClient
    private lateinit var tpActivityApiClient: TPActivityApiClient
    private lateinit var tpUserRepository: TPUserRepository
    private lateinit var tpAttachmentService: TPAttachmentService
    private lateinit var repository: TPActivityRepository

    @BeforeEach
    fun setUp() {
        tpWorkoutApiClient = mock(TPWorkoutApiClient::class.java)
        tpActivityApiClient = mock(TPActivityApiClient::class.java)
        tpUserRepository = mock(TPUserRepository::class.java)
        tpAttachmentService = mock(TPAttachmentService::class.java)

        `when`(tpUserRepository.getUser()).thenReturn(TPUser("4628084", true, false))

        repository = TPActivityRepository(
            tpWorkoutApiClient,
            tpActivityApiClient,
            tpUserRepository,
            TPToWorkoutConverter(objectMapper),
            tpAttachmentService,
            objectMapper,
        )
    }

    private fun <T> eqNonNull(value: T): T {
        eq(value)
        return value
    }

    private fun anyCreateRequest(): CreateTPWorkoutRequestDTO {
        any(CreateTPWorkoutRequestDTO::class.java)
        return CreateTPWorkoutRequestDTO(
            athleteId = "",
            workoutDay = LocalDate.now(),
            workoutTypeValueId = 100,
            workoutSubTypeId = null,
            title = "",
            description = null,
            totalTime = null,
            totalTimePlanned = null,
            tssActual = null,
            tssPlanned = null,
            ifPlanned = null,
            structure = null,
            startTime = null,
        )
    }

    private fun anyUploadRequest(): TPUploadRequest {
        any(TPUploadRequest::class.java)
        return TPUploadRequest("", "", "")
    }

    private fun sampleTpWorkout(
        workoutId: Long,
        workoutDay: LocalDateTime = LocalDateTime.of(2026, 2, 10, 0, 0),
        title: String? = null,
        description: String? = null,
        startTime: String? = null,
        totalTime: Double? = null,
        totalTimePlanned: Double? = null,
        tssPlanned: Int? = null,
        tssSource: Int? = null,
        completed: Boolean? = null,
    ) = TPWorkoutCalendarDTO(
        workoutId = workoutId,
        workoutDay = workoutDay,
        athleteId = 4628084L,
        workoutTypeValueId = 2,
        workoutType = "Bike",
        title = title,
        description = description,
        coachComments = null,
        startTime = startTime,
        startTimePlanned = null,
        lastModifiedDate = null,
        totalTimePlanned = totalTimePlanned,
        tssPlanned = tssPlanned,
        ifPlanned = null,
        distancePlanned = null,
        caloriesPlanned = null,
        energyPlanned = null,
        elevationGainPlanned = null,
        velocityPlanned = null,
        totalTime = totalTime,
        distance = null,
        calories = null,
        energy = null,
        rpe = null,
        feeling = null,
        `if` = null,
        tssSource = tssSource,
        tssActual = null,
        normalizedPowerActual = null,
        powerAverage = null,
        powerMaximum = null,
        torqueAverage = null,
        torqueMaximum = null,
        heartRateAverage = null,
        heartRateMaximum = null,
        heartRateMinimum = null,
        cadenceAverage = null,
        cadenceMaximum = null,
        elevationGain = null,
        elevationLoss = null,
        elevationAverage = null,
        elevationMaximum = null,
        elevationMinimum = null,
        velocityAverage = null,
        velocityMaximum = null,
        normalizedSpeedActual = null,
        complianceTssPercent = null,
        complianceDurationPercent = null,
        complianceDistancePercent = null,
        personalRecordCount = null,
        orderOnDay = null,
        userTags = null,
        isItAnOr = null,
        publicSettingValue = null,
        sharedWorkoutInformationKey = null,
        sharedWorkoutInformationExpireKey = null,
        completed = completed,
        isLocked = null,
        isHidden = null,
        workoutDeviceSource = null,
        hasPrivateWorkoutNoteForCaller = null,
        code = null,
        workoutSubTypeId = 4,
        equipmentBikeId = null,
        equipmentShoeId = null,
        poolLengthOptionId = null,
        structure = null,
        workoutComments = emptyList(),
        tempMax = null,
        tempMin = null,
        tempAvg = null,
        syncedTo = emptyList(),
        newComment = null,
        distanceCustomized = null,
        distanceUnitsCustomized = null,
    )

    @Test
    fun `should upload FIT and update title description and RPE for Strava activity`() {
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
        )

        val uploadedWorkout = sampleTpWorkout(
            workoutId = 50001L,
            title = "Bike",
            startTime = "2026-02-10T08:00:00",
            totalTime = 1.5,
            tssSource = 1,
            completed = true,
        )

        `when`(tpWorkoutApiClient.getWorkouts("4628084", "2026-02-10", "2026-02-10"))
            .thenReturn(emptyList())
            .thenReturn(listOf(uploadedWorkout))
        `when`(tpActivityApiClient.uploadActivity(eqNonNull("4628084"), anyUploadRequest()))
            .thenReturn(ResponseEntity.ok(""))

        val saved = repository.saveActivities(listOf(activity), listOf(ActivityType.ACTIVITY, ActivityType.RPE))
        assertEquals(1, saved)

        val uploadInvocations = mockingDetails(tpActivityApiClient).invocations
            .filter { it.method.name == "uploadActivity" }
        assertEquals(1, uploadInvocations.size)
        val uploadReq = uploadInvocations.first().getArgument<TPUploadRequest>(1)
        assertEquals("2026-02-10", uploadReq.workoutDay)
        assertEquals("999.fit", uploadReq.fileName)
        assertEquals(fitBase64, uploadReq.data)

        val updateInvocations = mockingDetails(tpActivityApiClient).invocations
            .filter { it.method.name == "updateActivity" }
        assertEquals(1, updateInvocations.size)
        assertEquals("4628084", updateInvocations.first().getArgument<String>(0))
        assertEquals(50001L, updateInvocations.first().getArgument<Long>(1))
        val updatedJson = objectMapper.readTree(updateInvocations.first().getArgument<String>(2))
        assertEquals("Morning Gravel", updatedJson.get("title").asText())
        assertTrue(updatedJson.get("description").asText().contains("Nice ride"))
        assertTrue(updatedJson.get("description").asText().contains("stravaId=strava_999"))
        assertEquals(7, updatedJson.get("rpe").asInt())
    }

    @Test
    fun `should create manual TP workout for Strava activity without FIT resource`() {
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
                averageHeartrate = 118.4,
                maxHeartrate = 152,
                calories = 340,
            ),
        )

        `when`(tpWorkoutApiClient.getWorkouts("4628084", "2026-02-11", "2026-02-11"))
            .thenReturn(emptyList())

        val saved = repository.saveActivities(listOf(activity), listOf(ActivityType.ACTIVITY, ActivityType.RPE))
        assertEquals(1, saved)

        val createInvocations = mockingDetails(tpWorkoutApiClient).invocations
            .filter { it.method.name == "createAndPlanWorkout" }
        assertEquals(1, createInvocations.size)
        assertEquals("4628084", createInvocations.first().getArgument<String>(0))
        val req = createInvocations.first().getArgument<CreateTPWorkoutRequestDTO>(1)
        assertEquals("Gym Session", req.title)
        assertEquals(9, req.workoutTypeValueId)
        assertEquals(LocalDate.of(2026, 2, 11), req.workoutDay)
        assertEquals(1.0, req.totalTime)
        assertEquals(118, req.heartRateAverage)
        assertEquals(152, req.heartRateMaximum)
        assertEquals(340, req.calories)
        assertEquals(8, req.rpe)
        assertEquals(true, req.completed)
        assertTrue(req.description!!.contains("Upper body"))
        assertTrue(req.description!!.contains("stravaId=strava_888"))
        verify(tpActivityApiClient, never()).uploadActivity(anyString(), anyUploadRequest())
    }

    @Test
    fun `should skip duplicate Strava activity already existing in TrainingPeaks`() {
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

        val existing = sampleTpWorkout(
            workoutId = 60001L,
            workoutDay = LocalDateTime.of(2026, 2, 12, 0, 0),
            title = "Tempo Run",
            description = "//////////\nstravaId=strava_777",
            totalTime = 0.75,
            completed = true,
        )

        `when`(tpWorkoutApiClient.getWorkouts("4628084", "2026-02-12", "2026-02-12"))
            .thenReturn(listOf(existing))

        val saved = repository.saveActivities(listOf(activity), listOf(ActivityType.ACTIVITY))
        assertEquals(0, saved)

        verify(tpWorkoutApiClient, never()).createAndPlanWorkout(anyString(), anyCreateRequest())
        verify(tpActivityApiClient, never()).uploadActivity(anyString(), anyUploadRequest())
        verify(tpActivityApiClient, never()).updateActivity(anyString(), anyLong(), anyString())
    }

    @Test
    fun `should still upload Strava FIT when only an uncompleted planned workout exists on same day`() {
        val fitBase64 = Base64.getEncoder().encodeToString(byteArrayOf(4, 5, 6))
        val activity = Activity(
            workoutId = 666L,
            startedAt = LocalDateTime.of(2026, 2, 13, 7, 30),
            type = TrainingType.BIKE,
            title = "Sweet Spot",
            description = null,
            resource = fitBase64,
            fileName = "666.fit",
            rpe = null,
            feel = null,
            sourcePlatform = Platform.STRAVA,
            externalId = "strava_666",
            sportType = "Ride",
        )

        val plannedWorkout = sampleTpWorkout(
            workoutId = 70001L,
            workoutDay = LocalDateTime.of(2026, 2, 13, 0, 0),
            title = "Sweet Spot",
            totalTime = null,
            totalTimePlanned = 1.0,
            tssPlanned = 70,
            tssSource = 0,
            completed = null,
        )

        `when`(tpWorkoutApiClient.getWorkouts("4628084", "2026-02-13", "2026-02-13"))
            .thenReturn(listOf(plannedWorkout))
        `when`(tpActivityApiClient.uploadActivity(eqNonNull("4628084"), anyUploadRequest()))
            .thenReturn(ResponseEntity.ok("""{"workoutId":70001}"""))
        `when`(tpWorkoutApiClient.getWorkout("4628084", 70001L))
            .thenReturn(plannedWorkout)

        val saved = repository.saveActivities(listOf(activity), listOf(ActivityType.ACTIVITY))
        assertEquals(1, saved)

        verify(tpActivityApiClient, times(1)).uploadActivity(eqNonNull("4628084"), anyUploadRequest())
        verify(tpActivityApiClient, times(1)).updateActivity(eqNonNull("4628084"), eq(70001L), anyString())
    }
}
