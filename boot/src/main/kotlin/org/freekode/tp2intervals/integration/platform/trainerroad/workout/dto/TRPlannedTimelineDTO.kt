package org.freekode.tp2intervals.integration.platform.trainerroad.workout.dto

import com.fasterxml.jackson.annotation.JsonProperty
import java.time.LocalDate
import java.time.LocalDateTime

class TRPlannedTimelineDTO(
    @JsonProperty("PlannedActivities")
    val plannedActivities: List<PlannedActivity>,
    @JsonProperty("Start")
    val start: LocalDateTime?,
    @JsonProperty("End")
    val end: LocalDateTime?,
) {
    class PlannedActivity(
        @JsonProperty("Date")
        val date: Date,
        @JsonProperty("WorkoutId")
        val workoutId: Long?,
    )

    class Date(
        @JsonProperty("Year") val year: Int,
        @JsonProperty("Month") val month: Int,
        @JsonProperty("Day") val day: Int,
    ) {
        fun toLocalDate(): LocalDate = LocalDate.of(year, month, day)
    }
}
