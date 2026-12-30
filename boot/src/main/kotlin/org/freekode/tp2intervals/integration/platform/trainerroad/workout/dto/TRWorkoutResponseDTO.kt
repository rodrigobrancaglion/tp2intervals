package org.freekode.tp2intervals.integration.platform.trainerroad.workout.dto

import com.fasterxml.jackson.annotation.JsonAlias
import com.fasterxml.jackson.annotation.JsonProperty

class TRWorkoutResponseDTO(
    @JsonProperty("Workout")
    @JsonAlias("workout")
    val workout: TRWorkout,
) {
    class TRWorkout(
        @JsonProperty("Details")
        @JsonAlias("details")
        val details: TRWorkoutDetailsDTO,
        @JsonProperty("IntervalData")
        @JsonAlias("intervalData")
        val intervalData: List<IntervalsDataDTO> = emptyList(),
        @JsonProperty("WorkoutData")
        @JsonAlias("workoutData")
        val workoutData: List<WorkoutDataDTO> = emptyList(),
    )

    class WorkoutDataDTO(
        @JsonProperty("Tick") @JsonAlias("tick") val tick: Double?,
        @JsonProperty("FtpPercent") @JsonAlias("ftpPercent") val ftpPercent: Double?,
    )

    class IntervalsDataDTO(
        @JsonProperty("Start")
        @JsonAlias("start")
        val start: Double,
        @JsonProperty("End")
        @JsonAlias("end")
        val end: Double,
        @JsonProperty("Name")
        @JsonAlias("name")
        val name: String,
        @JsonProperty("IsFake")
        @JsonAlias("isFake")
        val isFake: Boolean,
        @JsonProperty("TestInterval")
        @JsonAlias("testInterval")
        val testInterval: Boolean,
        @JsonProperty("StartTargetPowerPercent")
        @JsonAlias("startTargetPowerPercent")
        val startTargetPowerPercent: Double? = null,
        @JsonProperty("EndTargetPowerPercent")
        @JsonAlias("endTargetPowerPercent")
        val endTargetPowerPercent: Double? = null,
        @JsonProperty("StartTarget")
        @JsonAlias("startTarget")
        val startTarget: List<Double>? = null,
    ) {
    }
}