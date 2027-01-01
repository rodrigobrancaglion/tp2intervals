package org.freekode.tp2intervals.integration.platform.trainingpeaks.workout.dto

import com.fasterxml.jackson.annotation.JsonInclude
import org.freekode.tp2intervals.domain.ActivityType
import org.freekode.tp2intervals.domain.BaseType
import org.freekode.tp2intervals.domain.PlatformTrainingMapper
import org.freekode.tp2intervals.domain.activity.Activity
import org.freekode.tp2intervals.domain.workout.Workout
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

class CreateTPWorkoutRequestDTO(
    var athleteId: String,
    var workoutDay: LocalDate,
    var workoutTypeValueId: Int,
    var workoutSubTypeId: Int?,
    var title: String,
    var description: String?,
    var totalTime: Double?,
    var totalTimePlanned: Double?,
    var tssActual: Int?,
    var tssPlanned: Int?,
    val ifPlanned: Double?,
    var structure: String?,
    val startTime: LocalDateTime?,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    var distance: Double? = null,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    var calories: Int? = null,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    var elevationGain: Double? = null,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    var heartRateAverage: Int? = null,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    var heartRateMaximum: Int? = null,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    var powerAverage: Double? = null,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    var normalizedPowerActual: Double? = null,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    var cadenceAverage: Int? = null,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    var velocityAverage: Double? = null,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    var velocityMaximum: Double? = null,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    var rpe: Int? = null,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    var completed: Boolean? = null,
) {

    companion object {

        fun planWorkout(
            athleteId: String, workout: Workout, structureStr: String?
        ): CreateTPWorkoutRequestDTO {

            val typeTraining = PlatformTrainingMapper.mapIntervalsToTp(workout.details)

            return CreateTPWorkoutRequestDTO(
                athleteId,
                workout.date?.toLocalDate() ?: LocalDate.now(),
                typeTraining.category.toInt(),
                typeTraining.typeName?.toInt(),
                workout.details.name,
                workout.details.externalData.toSimpleString(),
                null,
                workout.details.duration?.toMinutes()?.toDouble()?.div(60),
                null,
                workout.details.tssPlanned,
                convertIcuIntensityToIf(workout.details.ifPlanned),
                structureStr,
                workout.date ?: LocalDateTime.now(),
            )
        }

        fun fromManualActivity(
            athleteId: String,
            activity: Activity,
            types: List<BaseType>,
            workoutTypeValueId: Int,
            workoutSubTypeId: Int?,
            description: String?,
        ): CreateTPWorkoutRequestDTO {
            val durationSeconds = activity.metrics?.movingTimeSeconds ?: activity.metrics?.elapsedTimeSeconds
            val totalTimeHours = durationSeconds?.toDouble()?.div(3600.0)
            val rpe = if (types.contains(ActivityType.RPE)) activity.rpe else null

            return CreateTPWorkoutRequestDTO(
                athleteId = athleteId,
                workoutDay = activity.startedAt?.toLocalDate() ?: LocalDate.now(),
                workoutTypeValueId = workoutTypeValueId,
                workoutSubTypeId = workoutSubTypeId,
                title = activity.title ?: "Strava Activity ${activity.workoutId}",
                description = description,
                totalTime = totalTimeHours,
                totalTimePlanned = null,
                tssActual = null,
                tssPlanned = null,
                ifPlanned = null,
                structure = null,
                startTime = activity.startedAt ?: LocalDateTime.now(),
                distance = activity.metrics?.distanceMeters,
                calories = activity.metrics?.calories,
                elevationGain = activity.metrics?.totalElevationGainMeters,
                heartRateAverage = activity.metrics?.averageHeartrate?.roundToInt(),
                heartRateMaximum = activity.metrics?.maxHeartrate,
                powerAverage = activity.metrics?.averageWatts,
                normalizedPowerActual = activity.metrics?.weightedAverageWatts?.toDouble(),
                cadenceAverage = activity.metrics?.averageCadence?.roundToInt(),
                velocityAverage = activity.metrics?.averageSpeed,
                velocityMaximum = activity.metrics?.maxSpeed,
                rpe = rpe,
                completed = true,
            )
        }

        fun convertIcuIntensityToIf(icuIntensity: Double?): Double? {
            if (icuIntensity == null) return null

            return BigDecimal(icuIntensity / 100.0)
                .setScale(2, RoundingMode.HALF_UP)
                .toDouble()
        }

    }
}
