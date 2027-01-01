package org.freekode.tp2intervals.integration.platform.strava.activity.dto

/**
 * Detailed activity DTO returned by Strava GET /api/v3/activities/{id}.
 */
data class StravaDetailedActivityDTO(
    val id: Long,
    val name: String? = null,
    val description: String? = null,
    val type: String? = null,
    val sport_type: String? = null,
    val start_date: String? = null,
    val start_date_local: String? = null,
    val distance: Double? = null,
    val moving_time: Int? = null,
    val elapsed_time: Int? = null,
    val total_elevation_gain: Double? = null,
    val average_heartrate: Double? = null,
    val max_heartrate: Double? = null,
    val average_watts: Double? = null,
    val weighted_average_watts: Int? = null,
    val max_watts: Int? = null,
    val kilojoules: Double? = null,
    val calories: Double? = null,
    val average_cadence: Double? = null,
    val average_speed: Double? = null,
    val max_speed: Double? = null,
    val average_temp: Double? = null,
    val device_name: String? = null,
    val trainer: Boolean? = null,
    val commute: Boolean? = null,
    val manual: Boolean? = null,
    val perceived_exertion: Double? = null,
    val laps: List<StravaLapDTO> = emptyList(),
)

data class StravaLapDTO(
    val lap_index: Int? = null,
    val start_date: String? = null,
    val elapsed_time: Int? = null,
    val moving_time: Int? = null,
    val distance: Double? = null,
    val total_elevation_gain: Double? = null,
    val average_speed: Double? = null,
    val max_speed: Double? = null,
    val average_cadence: Double? = null,
    val average_watts: Double? = null,
    val average_heartrate: Double? = null,
    val max_heartrate: Double? = null,
)

data class StravaStreamDTO(
    val type: String? = null,
    val data: List<Any?> = emptyList(),
    val series_type: String? = null,
    val original_size: Int? = null,
    val resolution: String? = null,
)
