package org.freekode.tp2intervals.integration.platform.intervalsicu.activity.dto

import com.fasterxml.jackson.annotation.JsonInclude
import org.freekode.tp2intervals.domain.TrainingType
import org.freekode.tp2intervals.integration.platform.intervalsicu.mapper.IcuTrainingTypeMapper
import java.time.LocalDateTime

class IcuActivity(
    val id: String,
    val paired_event_id: Long?,
    val name: String?,
    val description: String?,
    val start_date_local: LocalDateTime?,
    val type: String?,
    val moving_time: Long?,
    val icu_training_load: Int?,
    val icu_rpe: Int?,
    val feel: Int?,
    val external_id: String? = null,
) {
    constructor(
        paired_event_id: Long?,
        icu_rpe: Int?,
        feel: Int?
    ) : this("", paired_event_id, null, null, null, null, null, null, icu_rpe, feel)

    fun mapType(): TrainingType = type?.let { IcuTrainingTypeMapper.getByValue(it) } ?: TrainingType.UNKNOWN
}

@JsonInclude(JsonInclude.Include.NON_NULL)
data class IcuManualActivityRequestDTO(
    val start_date_local: String,
    val type: String,
    val name: String?,
    val description: String? = null,
    val moving_time: Int? = null,
    val elapsed_time: Int? = null,
    val distance: Double? = null,
    val total_elevation_gain: Double? = null,
    val average_heartrate: Double? = null,
    val max_heartrate: Int? = null,
    val icu_average_watts: Double? = null,
    val average_cadence: Double? = null,
    val calories: Int? = null,
    val trainer: Boolean? = null,
    val commute: Boolean? = null,
    val icu_rpe: Int? = null,
    val external_id: String? = null,
)

@JsonInclude(JsonInclude.Include.NON_NULL)
data class IcuActivityUpdateDTO(
    val name: String? = null,
    val description: String? = null,
    val type: String? = null,
    val trainer: Boolean? = null,
    val commute: Boolean? = null,
    val icu_rpe: Int? = null,
    val external_id: String? = null,
)