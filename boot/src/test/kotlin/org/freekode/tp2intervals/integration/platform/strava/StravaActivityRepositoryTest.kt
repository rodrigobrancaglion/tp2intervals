package org.freekode.tp2intervals.integration.platform.strava

import com.garmin.fit.Decode
import com.garmin.fit.MesgBroadcaster
import com.garmin.fit.RecordMesgListener
import com.garmin.fit.SessionMesgListener
import com.garmin.fit.Sport
import org.freekode.tp2intervals.domain.Platform
import org.freekode.tp2intervals.integration.platform.strava.activity.StravaActivityApiClient
import org.freekode.tp2intervals.integration.platform.strava.activity.StravaActivityRepository
import org.freekode.tp2intervals.integration.platform.strava.activity.StravaActivityUploadClient
import org.freekode.tp2intervals.integration.platform.strava.activity.StravaSportType
import org.freekode.tp2intervals.integration.platform.strava.activity.dto.StravaActivityResponseDTO
import org.freekode.tp2intervals.integration.platform.strava.activity.dto.StravaDetailedActivityDTO
import org.freekode.tp2intervals.integration.platform.strava.activity.dto.StravaStreamDTO
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockito.Mockito.*
import java.io.ByteArrayInputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.*

class StravaActivityRepositoryTest {

    private val uploadClient = mock(StravaActivityUploadClient::class.java)
    private val apiClient = mock(StravaActivityApiClient::class.java)
    private val repository = StravaActivityRepository(uploadClient, apiClient)

    @Test
    fun `should map all 60 Strava sport types`() {
        assertEquals(60, StravaSportType.entries.size)
        assertEquals(StravaSportType.MTB, StravaSportType.fromStravaValue("MTB"))
        assertEquals(StravaSportType.MTB, StravaSportType.fromStravaValue("MountainBikeRide"))
        assertEquals(StravaSportType.HIIT, StravaSportType.fromStravaValue("HIIT"))
        assertEquals(StravaSportType.HIIT, StravaSportType.fromStravaValue("HighIntensityIntervalTraining"))
        assertEquals(StravaSportType.VIRTUAL_ROWING, StravaSportType.fromStravaValue("Virtual Rowing"))
        assertEquals(StravaSportType.STAIR_STEPPER, StravaSportType.fromStravaValue("Stair-Stepper"))
        assertEquals(StravaSportType.PADEL, StravaSportType.fromStravaValue("Padel"))
    }

    @Test
    fun `should filter by selected sportTypes before fetching details and streams and build FIT`() {
        val startDate = LocalDate.of(2026, 2, 10)
        val endDate = LocalDate.of(2026, 2, 10)

        val rideSummary = StravaActivityResponseDTO(
            id = 101L,
            name = "Morning Gravel",
            start_date = "2026-02-10T07:00:00Z",
            start_date_local = "2026-02-10T08:00:00Z",
            type = "Ride",
            sport_type = "GravelRide",
            distance = 42000.0,
            moving_time = 5400,
            elapsed_time = 5600,
            total_elevation_gain = 450.0,
            trainer = false,
            commute = false,
        )
        val runSummary = StravaActivityResponseDTO(
            id = 102L,
            name = "Evening Run",
            start_date = "2026-02-10T17:00:00Z",
            start_date_local = "2026-02-10T18:00:00Z",
            type = "Run",
            sport_type = "Run",
            distance = 10000.0,
            moving_time = 3000,
            elapsed_time = 3050,
            total_elevation_gain = 50.0,
            trainer = false,
            commute = false,
        )

        `when`(apiClient.getAthleteActivities(anyLong(), anyLong(), eq(1), eq(200)))
            .thenReturn(listOf(rideSummary, runSummary))

        `when`(apiClient.getActivityById(101L)).thenReturn(
            StravaDetailedActivityDTO(
                id = 101L,
                name = "Morning Gravel",
                description = "Zone 2 gravel spin",
                type = "Ride",
                sport_type = "GravelRide",
                start_date = "2026-02-10T07:00:00Z",
                start_date_local = "2026-02-10T08:00:00Z",
                distance = 42000.0,
                moving_time = 5400,
                elapsed_time = 5600,
                total_elevation_gain = 450.0,
                average_heartrate = 142.5,
                max_heartrate = 168.0,
                average_watts = 210.0,
                weighted_average_watts = 222,
                max_watts = 520,
                calories = 1120.0,
                average_cadence = 86.0,
                average_speed = 7.77,
                max_speed = 13.5,
                average_temp = 14.0,
                device_name = "Garmin Edge 840",
                trainer = false,
                commute = false,
                perceived_exertion = 6.0,
            )
        )

        `when`(apiClient.getActivityStreams(eq(101L), anyString(), eq(true))).thenReturn(
            mapOf(
                "time" to StravaStreamDTO("time", listOf(0, 1, 2)),
                "heartrate" to StravaStreamDTO("heartrate", listOf(120, 130, 140)),
                "watts" to StravaStreamDTO("watts", listOf(180, 200, 220)),
                "cadence" to StravaStreamDTO("cadence", listOf(84, 86, 88)),
                "distance" to StravaStreamDTO("distance", listOf(0.0, 7.5, 15.2)),
                "altitude" to StravaStreamDTO("altitude", listOf(100.0, 100.5, 101.0)),
                "velocity_smooth" to StravaStreamDTO("velocity_smooth", listOf(7.5, 7.6, 7.8)),
                "latlng" to StravaStreamDTO("latlng", listOf(listOf(45.0, 9.0), listOf(45.0001, 9.0001), listOf(45.0002, 9.0002))),
                "temp" to StravaStreamDTO("temp", listOf(14, 14, 14)),
            )
        )

        val result = repository.getActivities(startDate, endDate, listOf("GravelRide"))

        assertEquals(1, result.size)
        val activity = result.first()
        assertEquals(101L, activity.workoutId)
        assertEquals(Platform.STRAVA, activity.sourcePlatform)
        assertEquals("strava_101", activity.externalId)
        assertEquals("Morning Gravel", activity.title)
        assertEquals("Zone 2 gravel spin", activity.description)
        assertEquals("GravelRide", activity.sportType)
        assertEquals(LocalDateTime.of(2026, 2, 10, 8, 0, 0), activity.startedAt)
        assertEquals(6, activity.rpe)
        assertNotNull(activity.resource)

        // Verify Run (102) was filtered out BEFORE calling detail/streams
        verify(apiClient, never()).getActivityById(102L)
        verify(apiClient, never()).getActivityStreams(eq(102L), anyString(), eq(true))

        // Decode generated FIT bytes to verify validity and HR/power/sport fields
        val fitBytes = Base64.getDecoder().decode(activity.resource)
        val recordsHr = mutableListOf<Short>()
        var decodedSport: Sport? = null
        val decode = Decode()
        val broadcaster = MesgBroadcaster(decode)
        broadcaster.addListener(RecordMesgListener { rec ->
            rec.heartRate?.let { recordsHr.add(it) }
        })
        broadcaster.addListener(SessionMesgListener { sess ->
            decodedSport = sess.sport
        })
        ByteArrayInputStream(fitBytes).use { decode.read(it, broadcaster) }

        assertEquals(listOf<Short>(120, 130, 140), recordsHr)
        assertEquals(Sport.CYCLING, decodedSport)
    }

    @Test
    fun `should return activity without resource when Strava has no streams`() {
        val date = LocalDate.of(2026, 2, 11)
        val summary = StravaActivityResponseDTO(
            id = 202L,
            name = "Gym Session",
            start_date = "2026-02-11T17:00:00Z",
            start_date_local = "2026-02-11T18:00:00Z",
            type = "WeightTraining",
            sport_type = "WeightTraining",
            moving_time = 3600,
            elapsed_time = 3600,
        )

        `when`(apiClient.getAthleteActivities(anyLong(), anyLong(), eq(1), eq(200)))
            .thenReturn(listOf(summary))
        `when`(apiClient.getActivityById(202L)).thenReturn(
            StravaDetailedActivityDTO(
                id = 202L,
                name = "Gym Session",
                description = "Upper body",
                type = "WeightTraining",
                sport_type = "WeightTraining",
                start_date = "2026-02-11T17:00:00Z",
                start_date_local = "2026-02-11T18:00:00Z",
                moving_time = 3600,
                elapsed_time = 3600,
                average_heartrate = 115.0,
                max_heartrate = 148.0,
                calories = 320.0,
            )
        )
        `when`(apiClient.getActivityStreams(eq(202L), anyString(), eq(true))).thenReturn(null)

        val result = repository.getActivities(date, date, listOf("WeightTraining"))

        assertEquals(1, result.size)
        val activity = result.first()
        assertNull(activity.resource)
        assertEquals("WeightTraining", activity.sportType)
        assertEquals("Upper body", activity.description)
        assertEquals(115.0, activity.metrics?.averageHeartrate)
        assertEquals(148, activity.metrics?.maxHeartrate)
        assertEquals(320, activity.metrics?.calories)
    }
}
