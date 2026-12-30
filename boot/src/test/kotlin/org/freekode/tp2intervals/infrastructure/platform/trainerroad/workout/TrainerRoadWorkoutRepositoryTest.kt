package org.freekode.tp2intervals.integration.platform.trainerroad.workout

import config.mock.ObjectMapperFactory
import config.mock.TRApiClientMock
import org.freekode.tp2intervals.domain.ExternalData
import org.freekode.tp2intervals.domain.TrainingType
import org.freekode.tp2intervals.domain.workout.structure.SingleStep
import org.freekode.tp2intervals.domain.workout.structure.WorkoutStructure
import org.freekode.tp2intervals.integration.platform.trainerroad.TRApiClientService
import org.freekode.tp2intervals.integration.platform.trainerroad.TRApiClient
import org.freekode.tp2intervals.integration.PlatformException
import org.freekode.tp2intervals.integration.platform.trainerroad.workout.dto.TRPlannedTimelineDTO
import org.freekode.tp2intervals.integration.platform.trainerroad.workout.dto.TRWorkoutResponseDTO
import org.freekode.tp2intervals.integration.platform.trainerroad.configuration.TrainerRoadConfiguration
import org.freekode.tp2intervals.integration.platform.trainerroad.configuration.TrainerRoadConfigurationRepository
import org.freekode.tp2intervals.integration.platform.trainerroad.member.TRUsernameRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.springframework.cloud.openfeign.support.SpringMvcContract
import org.springframework.util.ResourceUtils
import java.time.LocalDate

class TrainerRoadWorkoutRepositoryTest {
    private val objectMapper = ObjectMapperFactory.objectMapper()

    private val trainerRoadApiClient = TRApiClientMock(
        objectMapper,
        ResourceUtils.getFile("classpath:tr-workoutsdetails-simple.json").inputStream(),
        ResourceUtils.getFile("classpath:tr-workoutsdetails-complex.json").inputStream(),
        ResourceUtils.getFile("classpath:tr-workoutsdetails-another.json").inputStream(),
    )

    private val trainerRoadConfigurationRepository = trainerRoadConfigurationRepository()

    private val trApiClientService =
        TRApiClientService(trainerRoadApiClient, trainerRoadConfigurationRepository)

    private val TRWorkoutRepository =
        TRWorkoutRepository(mock(TRUsernameRepository::class.java), trApiClientService)

    @Test
    fun `planned timeline request omits legacy format headers and date parameters`() {
        val requests = SpringMvcContract().parseAndValidateMetadata(TRApiClient::class.java)
        val planned = requests.single { it.configKey().startsWith("TRApiClient#getPlannedTimeline(") }.template()
        val completed = requests.single { it.configKey().startsWith("TRApiClient#getTimeline(") }.template()

        assertEquals("/app/api/react-calendar/{memberId}/timeline", planned.url())
        assertTrue(planned.queries().isEmpty())
        assertTrue(planned.headers().keys.none {
            it.equals("trainerroad-jsonformat", true) || it.equals("tr-cache-control", true)
        })
        assertEquals(listOf("camel-case"), completed.headers()["trainerroad-jsonformat"]?.toList())
        assertTrue(completed.queries().isNotEmpty())
    }

    @Test
    fun `planned timeline uses PascalCase and refuses an incomplete range`() {
        val api = mock(TRApiClient::class.java)
        val timeline = objectMapper.readValue(
            """{"Start":"2026-11-23T00:00:00","End":"2026-11-24T00:00:00","PlannedActivities":[
                {"Date":{"Year":2026,"Month":11,"Day":23},"WorkoutId":5460}
            ]}""",
            TRPlannedTimelineDTO::class.java,
        )
        val details = objectMapper.readValue(
            ResourceUtils.getFile("classpath:tr-workoutsdetails-simple.json"),
            TRWorkoutResponseDTO::class.java,
        )
        `when`(api.getPlannedTimeline(123)).thenReturn(timeline)
        `when`(api.getWorkout("5460")).thenReturn(details)
        val service = TRApiClientService(api, trainerRoadConfigurationRepository)
        val date = LocalDate.of(2026, 11, 23)

        assertEquals(date, service.getWorkoutsFromCalendar(date, date, 123).single().date!!.toLocalDate())
        assertThrows(PlatformException::class.java) {
            service.getWorkoutsFromCalendar(date, date.plusDays(1), 123)
        }
    }

    @Test
    fun `sampled power data is preserved and missing samples are rejected`() {
        val json = """{"Workout":{"Details":{"Id":"1","WorkoutName":"Test","WorkoutDescription":"",
            "IsOutside":false,"Tss":10,"Duration":1},"IntervalData":[
            {"Start":0,"End":3,"Name":"Work","IsFake":false,"TestInterval":false}],
            "WorkoutData":[{"Tick":0,"FtpPercent":50},{"Tick":1,"FtpPercent":50},
            {"Tick":2,"FtpPercent":100}]}}"""
        val workout = TRWorkoutMapper().toWorkout(objectMapper.readValue(json, TRWorkoutResponseDTO::class.java), false)
        val steps = workout.structure!!.steps.map { it as SingleStep }
        assertEquals(listOf(50, 100), steps.map { it.target.start })
        assertEquals(listOf(2L, 1L), steps.map { it.length.value })

        val incomplete = json.replace("""{"Tick":1,"FtpPercent":50},""", "")
        assertThrows(PlatformException::class.java) {
            TRWorkoutMapper().toWorkout(objectMapper.readValue(incomplete, TRWorkoutResponseDTO::class.java), false)
        }
        val missingPower = json.replace(""""Tick":1,"FtpPercent":50""", """"Tick":1""")
        assertThrows(PlatformException::class.java) {
            TRWorkoutMapper().toWorkout(objectMapper.readValue(missingPower, TRWorkoutResponseDTO::class.java), false)
        }
        val missingTick = json.replace(""""Tick":1,"FtpPercent":50""", """"FtpPercent":50""")
        assertThrows(PlatformException::class.java) {
            TRWorkoutMapper().toWorkout(objectMapper.readValue(missingTick, TRWorkoutResponseDTO::class.java), false)
        }
    }

    @Test
    fun `should parse simple workout`() {
        // when
        val data = ExternalData(null, null, "simple")
        val workout = TRWorkoutRepository.getWorkoutFromLibrary(data)

        // then
        val structure = workout.structure!!

        assertEquals(TrainingType.VIRTUAL_BIKE, workout.details.type)
        assertEquals(WorkoutStructure.TargetUnit.FTP_PERCENTAGE, structure.target)
        assertEquals(11, structure.steps.size)
        assertEquals(5 * 60.toLong(), (structure.steps[0] as SingleStep).length.value)
        assertEquals(50, (structure.steps[0] as SingleStep).target.start)
        assertEquals(50, (structure.steps[0] as SingleStep).target.end)
        assertEquals(3 * 60.toLong(), (structure.steps[1] as SingleStep).length.value)
        assertEquals(60, (structure.steps[1] as SingleStep).target.start)
        assertEquals(60, (structure.steps[1] as SingleStep).target.end)
        assertEquals(13 * 60.toLong(), (structure.steps[2] as SingleStep).length.value)
        assertEquals(50, (structure.steps[2] as SingleStep).target.start)
        assertEquals(50, (structure.steps[2] as SingleStep).target.end)
    }

    @Test
    fun `should parse complex workout`() {
        // when
        val data = ExternalData(null, null, "complex")
        val workout = TRWorkoutRepository.getWorkoutFromLibrary(data)

        // then
        val structure = workout.structure!!

        assertEquals(TrainingType.VIRTUAL_BIKE, workout.details.type)
        assertEquals(WorkoutStructure.TargetUnit.FTP_PERCENTAGE, structure.target)
        assertEquals(23, structure.steps.size)
        assertEquals(4 * 60.toLong(), (structure.steps[0] as SingleStep).length.value)
        assertEquals(50, (structure.steps[0] as SingleStep).target.start)
        assertEquals(50, (structure.steps[0] as SingleStep).target.end)
        assertEquals(2 * 60.toLong(), (structure.steps[1] as SingleStep).length.value)
        assertEquals(55, (structure.steps[1] as SingleStep).target.start)
        assertEquals(55, (structure.steps[1] as SingleStep).target.end)
        assertEquals(2 * 60.toLong(), (structure.steps[2] as SingleStep).length.value)
        assertEquals(60, (structure.steps[2] as SingleStep).target.start)
        assertEquals(60, (structure.steps[2] as SingleStep).target.end)
    }

    @Test
    fun `should print wrong rest api response`() {
        // when
        val data = ExternalData(null, null, "another")
        val workout = TRWorkoutRepository.getWorkoutFromLibrary(data)

        // then
        val structure = workout.structure!!
        assertEquals(WorkoutStructure.TargetUnit.FTP_PERCENTAGE, structure.target)
        assertTrue(structure.steps.isNotEmpty())
    }

    @Test
    fun `should exclude html tags from description`() {
        val data = ExternalData(null, null, "simple")
        val workout = TRWorkoutRepository.getWorkoutFromLibrary(data)
        assertEquals(
            "simple is 4x3-minute intervals of leg-speed drills at a very low 60% FTP with 3 minutes of rest between intervals. " +
                    "Keep the pressure on the pedals light and your intensity low to moderate regardless of your cadence.",
            workout.details.description
        )
    }

    private fun trainerRoadConfigurationRepository(): TrainerRoadConfigurationRepository {
        val mock = mock(TrainerRoadConfigurationRepository::class.java)
        `when`(mock.getConfiguration()).thenReturn(TrainerRoadConfiguration(null, true))
        return mock
    }
}
