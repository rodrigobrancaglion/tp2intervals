package org.freekode.tp2intervals.integration.platform.trainerroad.workout

import org.freekode.tp2intervals.domain.ExternalData
import org.freekode.tp2intervals.domain.Platform
import org.freekode.tp2intervals.domain.TrainingType
import org.freekode.tp2intervals.domain.workout.Workout
import org.freekode.tp2intervals.domain.workout.WorkoutDetails
import org.freekode.tp2intervals.domain.workout.structure.*
import org.freekode.tp2intervals.integration.PlatformException
import org.freekode.tp2intervals.integration.platform.trainerroad.workout.dto.TRWorkoutDetailsDTO
import org.freekode.tp2intervals.integration.platform.trainerroad.workout.dto.TRWorkoutResponseDTO
import java.time.Duration
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

class TRWorkoutMapper {
    fun toWorkout(trWorkoutResponseDTO: TRWorkoutResponseDTO, removeHtmlTags: Boolean): Workout {
        val trWorkout: TRWorkoutResponseDTO.TRWorkout = trWorkoutResponseDTO.workout
        val steps = convertSteps(trWorkout.intervalData, trWorkout.workoutData)
        return Workout(
            toWorkoutDetails(trWorkout.details, removeHtmlTags),
            null,
            steps.takeIf { it.isNotEmpty() }
                ?.let { WorkoutStructure(WorkoutStructure.TargetUnit.FTP_PERCENTAGE, it) },
        )
    }

    fun toWorkoutDetails(detailsDTO: TRWorkoutDetailsDTO, removeHtmlTags: Boolean): WorkoutDetails {
        return WorkoutDetails(
            type = if (detailsDTO.isOutside) TrainingType.BIKE else TrainingType.VIRTUAL_BIKE,
            name = detailsDTO.workoutName,
            description = getDescription(detailsDTO.workoutDescription, removeHtmlTags),
            duration = Duration.ofMinutes(detailsDTO.duration.toLong()),
            tssPlanned = detailsDTO.tss,
            ifPlanned = null,
            externalData = ExternalData.empty().withTrainerRoad(detailsDTO.id),
            attachments = listOf()
        )
    }

    private fun convertSteps(
        intervals: List<TRWorkoutResponseDTO.IntervalsDataDTO>,
        workoutData: List<TRWorkoutResponseDTO.WorkoutDataDTO>,
    ): List<WorkoutStep> {
        val steps = mutableListOf<WorkoutStep>()
        val samples = workoutData.associateBy {
            it.tick?.takeIf { tick -> tick.isFinite() }
                ?: throw PlatformException(Platform.TRAINER_ROAD, "TrainerRoad workout has an invalid power sample time")
        }
        if (samples.size != workoutData.size) {
            throw PlatformException(Platform.TRAINER_ROAD, "TrainerRoad workout has duplicate power sample times")
        }

        for (interval in intervals) {
            if (interval.name == "Workout") {
                continue
            }
            if (samples.isNotEmpty()) {
                steps.addAll(convertSampledInterval(interval, samples))
                continue
            }
            val stepLength = StepLength.seconds((interval.end - interval.start).toLong())

            val name = if (interval.name == "Fake") "Step" else interval.name
            val start = interval.startTarget?.firstOrNull()?.roundToInt()
                ?: interval.startTargetPowerPercent?.roundToInt()
                ?: throw PlatformException(Platform.TRAINER_ROAD, "TrainerRoad interval has no power target")
            val end = interval.startTarget?.getOrNull(1)?.roundToInt()
                ?: interval.endTargetPowerPercent?.roundToInt()
                ?: start

            val singleStep =
                SingleStep(name, stepLength, StepTarget(start, end), null, false)
            steps.add(singleStep)
        }
        return steps
    }

    private fun convertSampledInterval(
        interval: TRWorkoutResponseDTO.IntervalsDataDTO,
        samples: Map<Double, TRWorkoutResponseDTO.WorkoutDataDTO>,
    ): List<SingleStep> {
        val start = interval.start.toLong()
        val end = interval.end.toLong()
        if (!interval.start.isFinite() || !interval.end.isFinite() ||
            start.toDouble() != interval.start || end.toDouble() != interval.end || end <= start
        ) {
            throw PlatformException(Platform.TRAINER_ROAD, "TrainerRoad interval has an invalid duration")
        }
        val name = if (interval.name == "Fake") "Step" else interval.name
        val steps = mutableListOf<SingleStep>()
        var segmentStart = start
        var minimum = Double.POSITIVE_INFINITY
        var maximum = Double.NEGATIVE_INFINITY
        fun addSegment(endTick: Long) {
            val target = ((minimum + maximum) / 2).roundToInt()
            steps.add(SingleStep(name, StepLength.seconds(endTick - segmentStart), StepTarget(target, target), null, false))
        }
        for (tick in start until end) {
            val value = samples[tick.toDouble()]?.ftpPercent
                ?: throw PlatformException(Platform.TRAINER_ROAD, "TrainerRoad interval is missing power samples")
            if (!value.isFinite() || value < 0 || value > Int.MAX_VALUE - 1.0) {
                throw PlatformException(Platform.TRAINER_ROAD, "TrainerRoad interval has an invalid power sample")
            }
            val nextMin = minOf(minimum, value)
            val nextMax = maxOf(maximum, value)
            if (ceil(nextMax - 1.0) > floor(nextMin + 1.0)) {
                addSegment(tick)
                segmentStart = tick
                minimum = value
                maximum = value
            } else {
                minimum = nextMin
                maximum = nextMax
            }
        }
        addSegment(end)
        return steps
    }

    private fun getDescription(description: String, removeHtmlTags: Boolean): String =
        if (removeHtmlTags) {
            description.replace("<[^>]*>".toRegex(), " ").replace("&" + "nbsp;", " ").replace("\\s+".toRegex(), " ")
        } else {
            description
        }.trim()
}
