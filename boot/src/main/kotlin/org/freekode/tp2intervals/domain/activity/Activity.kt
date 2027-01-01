package org.freekode.tp2intervals.domain.activity

import org.freekode.tp2intervals.domain.ActivityType
import org.freekode.tp2intervals.domain.BaseType
import org.freekode.tp2intervals.domain.Platform
import org.freekode.tp2intervals.domain.TrainingType
import org.freekode.tp2intervals.domain.workout.WorkoutComment
import org.freekode.tp2intervals.integration.utils.Base64
import org.springframework.core.io.Resource
import java.time.Instant
import java.time.LocalDateTime

data class ActivityMetrics(
    val movingTimeSeconds: Int? = null,
    val elapsedTimeSeconds: Int? = null,
    val distanceMeters: Double? = null,
    val totalElevationGainMeters: Double? = null,
    val averageHeartrate: Double? = null,
    val maxHeartrate: Int? = null,
    val averageWatts: Double? = null,
    val weightedAverageWatts: Int? = null,
    val maxWatts: Int? = null,
    val averageCadence: Double? = null,
    val averageSpeed: Double? = null,
    val maxSpeed: Double? = null,
    val calories: Int? = null,
    val averageTemp: Double? = null,
    val trainer: Boolean? = null,
    val commute: Boolean? = null,
    val startDateUtc: Instant? = null,
)

data class Activity(
    val workoutId: Long,
    val startedAt: LocalDateTime?,
    val type: TrainingType?,
    val title: String?,
    val description: String?,
    val resource: String?,
    val fileName: String?,
    val rpe: Int?,
    val feel: Int?,
    val deviceProductName: String? = null,
    var workoutComments: List<WorkoutComment> = emptyList(),
    val sourcePlatform: Platform? = null,
    val externalId: String? = null,
    val sportType: String? = null,
    val metrics: ActivityMetrics? = null,
) {
    constructor(workoutId: Long, rpe: Int?, feel: Int?) : this(workoutId, null, null, null, null, null, null, rpe, feel)

    fun withResource(resource: Resource, fileName: String) =
        Activity(workoutId, startedAt, type, title, null, Base64.encodeToString(resource), fileName, null, null)

    /**
     * Resets metrics based on requested sync types.
     */
    fun filterActivity(requestedTypes: List<BaseType>): Activity? {
        // If ID is invalid, return null so mapNotNull ignores this item
        if (this.workoutId.toInt() == 0) {
            return null
        }

        return this.copy(
            rpe = if (requestedTypes.contains(ActivityType.RPE)) this.rpe else null,
            feel = if (requestedTypes.contains(ActivityType.FEEL)) this.feel else null
        )
    }

    override fun toString(): String {
        return "workoutId=$workoutId " +
                "startedAt:$startedAt " +
                "type:$type " +
                "title:$title " +
                "description:$description " +
                "resource:- " +
                "fileName:$fileName " +
                "rpe:$rpe " +
                "feel:$feel " +
                "deviceProductName:$deviceProductName "
    }
}
