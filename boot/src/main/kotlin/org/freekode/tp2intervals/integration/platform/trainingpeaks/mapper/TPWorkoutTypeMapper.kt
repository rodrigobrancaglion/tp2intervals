package org.freekode.tp2intervals.integration.platform.trainingpeaks.mapper

import org.freekode.tp2intervals.domain.TrainingType
import org.freekode.tp2intervals.integration.platform.strava.activity.StravaSportType

class TPWorkoutTypeMapper {
    companion object Companion {
        private val typeMap = mapOf(
            TrainingType.SWIM to 1,
            TrainingType.BIKE to 2,
            TrainingType.GRAVEL_BIKE to 2,
            TrainingType.VIRTUAL_BIKE to 2,
            TrainingType.RUN to 3,
            TrainingType.BRICK to 4,
            TrainingType.RACE to 6, // ??
            TrainingType.DAY_OFF to 7,
            TrainingType.NOTE to 7,
            TrainingType.MTB to 8,
            TrainingType.STRENGTH to 9,
            TrainingType.WORKOUT to 9,
            TrainingType.WALK to 13,
            TrainingType.UNKNOWN to 100, // other
        )

        fun getByValue(value: Int?): TrainingType =
            typeMap.filterValues { it == value }.keys.firstOrNull() ?: TrainingType.UNKNOWN

        fun getByType(trainingType: TrainingType): Int = typeMap[trainingType] ?: 100

        /**
         * Maps a Strava sport type string (plus domain fallback) to a TrainingPeaks
         * (workoutTypeValueId, workoutSubTypeId) pair.
         */
        fun mapStravaSportToTpType(sportType: String?, fallbackType: TrainingType?): Pair<Int, Int?> {
            return when (StravaSportType.fromStravaValue(sportType)) {
                StravaSportType.SWIM,
                StravaSportType.OPEN_WATER_SWIM -> 1 to null

                StravaSportType.RIDE,
                StravaSportType.E_BIKE_RIDE,
                StravaSportType.VELOMOBILE -> 2 to 3

                StravaSportType.GRAVEL_RIDE -> 2 to 4
                StravaSportType.VIRTUAL_RIDE -> 2 to 49
                StravaSportType.TRACK_CYCLING -> 2 to 5
                StravaSportType.CYCLOCROSS -> 2 to 7
                StravaSportType.HANDCYCLE -> 2 to 9

                StravaSportType.RUN,
                StravaSportType.TRAIL_RUN,
                StravaSportType.VIRTUAL_RUN -> 3 to null

                StravaSportType.MTB,
                StravaSportType.E_MTB_RIDE -> 8 to null

                StravaSportType.WEIGHT_TRAINING,
                StravaSportType.CROSSFIT,
                StravaSportType.HIIT,
                StravaSportType.PILATES,
                StravaSportType.YOGA,
                StravaSportType.ELLIPTICAL,
                StravaSportType.STAIR_STEPPER,
                StravaSportType.WORKOUT -> 9 to null

                StravaSportType.NORDIC_SKI,
                StravaSportType.VIRTUAL_SKI,
                StravaSportType.ROLLER_SKI,
                StravaSportType.BACKCOUNTRY_SKI -> 11 to null

                StravaSportType.ROWING,
                StravaSportType.VIRTUAL_ROWING -> 12 to null

                StravaSportType.WALK,
                StravaSportType.HIKE -> 13 to null

                StravaSportType.OTHER -> getByType(fallbackType ?: TrainingType.UNKNOWN) to null
                else -> 5 to null // cross-training / other active sports
            }
        }
    }
}