package org.freekode.tp2intervals.integration.platform.strava.activity.dto

import org.freekode.tp2intervals.integration.platform.strava.activity.StravaSportType
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime

/**
 * Summary activity DTO returned by Strava GET /api/v3/athlete/activities.
 */
data class StravaActivityResponseDTO(
    val id: Long,
    val name: String,
    val start_date: String? = null,
    val start_date_local: String,
    val type: String,
    val sport_type: String? = null,
    val distance: Double? = null,
    val moving_time: Int? = null,
    val elapsed_time: Int? = null,
    val total_elevation_gain: Double? = null,
    val trainer: Boolean? = null,
    val commute: Boolean? = null,
) {
    fun resolvedSportType(): String = sport_type ?: type

    fun mapSport(): StravaSportType = StravaSportType.fromStravaValue(resolvedSportType())

    fun parsedStartDateLocal(): LocalDateTime = parseStravaLocalDateTime(start_date_local)

    companion object {
        fun parseStravaLocalDateTime(raw: String): LocalDateTime {
            val trimmed = raw.trim()
            return if (trimmed.endsWith("Z")) {
                LocalDateTime.parse(trimmed.removeSuffix("Z"))
            } else {
                try {
                    OffsetDateTime.parse(trimmed).toLocalDateTime()
                } catch (_: Exception) {
                    LocalDateTime.parse(trimmed)
                }
            }
        }

        fun parseStravaUtcInstant(raw: String?, fallbackLocal: LocalDateTime): Instant {
            if (!raw.isNullOrBlank()) {
                return try {
                    Instant.parse(raw.trim())
                } catch (_: Exception) {
                    OffsetDateTime.parse(raw.trim()).toInstant()
                }
            }
            return fallbackLocal.toInstant(java.time.ZoneOffset.UTC)
        }
    }
}
