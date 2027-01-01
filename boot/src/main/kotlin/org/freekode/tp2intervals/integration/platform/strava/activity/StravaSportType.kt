package org.freekode.tp2intervals.integration.platform.strava.activity

import com.garmin.fit.Sport
import com.garmin.fit.SubSport
import org.freekode.tp2intervals.domain.TrainingType

/**
 * Maps all supported Strava sport types to Intervals.icu activity types,
 * domain TrainingType, and Garmin FIT Sport/SubSport enums.
 */
enum class StravaSportType(
    val stravaSportType: String,
    val displayTitle: String,
    val icuType: String,
    val trainingType: TrainingType,
    val fitSport: Sport,
    val fitSubSport: SubSport,
    val aliases: Set<String> = emptySet(),
) {
    RIDE("Ride", "Ride", "Ride", TrainingType.BIKE, Sport.CYCLING, SubSport.GENERIC),
    MTB("MountainBikeRide", "MTB", "MountainBikeRide", TrainingType.MTB, Sport.CYCLING, SubSport.MOUNTAIN, setOf("MTB")),
    GRAVEL_RIDE("GravelRide", "Gravel Ride", "GravelRide", TrainingType.GRAVEL_BIKE, Sport.CYCLING, SubSport.GRAVEL_CYCLING),
    TRACK_CYCLING("TrackCycling", "Track Cycling", "TrackCycling", TrainingType.BIKE, Sport.CYCLING, SubSport.TRACK_CYCLING),
    RUN("Run", "Run", "Run", TrainingType.RUN, Sport.RUNNING, SubSport.GENERIC),
    TRAIL_RUN("TrailRun", "Trail Run", "TrailRun", TrainingType.RUN, Sport.RUNNING, SubSport.TRAIL),
    SWIM("Swim", "Swim", "Swim", TrainingType.SWIM, Sport.SWIMMING, SubSport.LAP_SWIMMING),
    VIRTUAL_RIDE("VirtualRide", "Virtual Ride", "VirtualRide", TrainingType.VIRTUAL_BIKE, Sport.CYCLING, SubSport.VIRTUAL_ACTIVITY),
    VIRTUAL_RUN("VirtualRun", "Virtual Run", "VirtualRun", TrainingType.RUN, Sport.RUNNING, SubSport.VIRTUAL_ACTIVITY),
    WEIGHT_TRAINING("WeightTraining", "Weight Training", "WeightTraining", TrainingType.STRENGTH, Sport.TRAINING, SubSport.STRENGTH_TRAINING),
    HIKE("Hike", "Hike", "Hike", TrainingType.WALK, Sport.HIKING, SubSport.GENERIC),
    WALK("Walk", "Walk", "Walk", TrainingType.WALK, Sport.WALKING, SubSport.GENERIC),
    ALPINE_SKI("AlpineSki", "Alpine Ski", "AlpineSki", TrainingType.UNKNOWN, Sport.ALPINE_SKIING, SubSport.GENERIC),
    BADMINTON("Badminton", "Badminton", "Badminton", TrainingType.UNKNOWN, Sport.RACKET, SubSport.BADMINTON),
    BACKCOUNTRY_SKI("BackcountrySki", "Backcountry Ski", "BackcountrySki", TrainingType.UNKNOWN, Sport.ALPINE_SKIING, SubSport.BACKCOUNTRY),
    CANOEING("Canoeing", "Canoeing", "Canoeing", TrainingType.UNKNOWN, Sport.PADDLING, SubSport.GENERIC),
    CROSSFIT("Crossfit", "Crossfit", "Crossfit", TrainingType.WORKOUT, Sport.FITNESS_EQUIPMENT, SubSport.CARDIO_TRAINING),
    CYCLOCROSS("Cyclocross", "Cyclocross", "Cyclocross", TrainingType.BIKE, Sport.CYCLING, SubSport.CYCLOCROSS),
    E_BIKE_RIDE("EBikeRide", "E-Bike Ride", "EBikeRide", TrainingType.BIKE, Sport.E_BIKING, SubSport.GENERIC),
    E_MTB_RIDE("EMountainBikeRide", "E-MTB Ride", "EMountainBikeRide", TrainingType.MTB, Sport.E_BIKING, SubSport.E_BIKE_MOUNTAIN),
    ELLIPTICAL("Elliptical", "Elliptical", "Elliptical", TrainingType.WORKOUT, Sport.FITNESS_EQUIPMENT, SubSport.ELLIPTICAL),
    GOLF("Golf", "Golf", "Golf", TrainingType.UNKNOWN, Sport.GOLF, SubSport.GENERIC),
    HANDCYCLE("Handcycle", "Handcycle", "Handcycle", TrainingType.BIKE, Sport.CYCLING, SubSport.HAND_CYCLING),
    HIIT("HighIntensityIntervalTraining", "HIIT", "HighIntensityIntervalTraining", TrainingType.WORKOUT, Sport.HIIT, SubSport.HIIT, setOf("HIIT")),
    HOCKEY("Hockey", "Hockey", "Hockey", TrainingType.UNKNOWN, Sport.HOCKEY, SubSport.GENERIC),
    ICE_SKATE("IceSkate", "Ice Skate", "IceSkate", TrainingType.UNKNOWN, Sport.ICE_SKATING, SubSport.GENERIC),
    INLINE_SKATE("InlineSkate", "Inline Skate", "InlineSkate", TrainingType.UNKNOWN, Sport.INLINE_SKATING, SubSport.GENERIC),
    KAYAKING("Kayaking", "Kayaking", "Kayaking", TrainingType.UNKNOWN, Sport.KAYAKING, SubSport.GENERIC),
    KITESURF("Kitesurf", "Kitesurf", "Kitesurf", TrainingType.UNKNOWN, Sport.KITESURFING, SubSport.GENERIC),
    NORDIC_SKI("NordicSki", "Nordic Ski", "NordicSki", TrainingType.UNKNOWN, Sport.CROSS_COUNTRY_SKIING, SubSport.GENERIC),
    VIRTUAL_SKI("VirtualSki", "Virtual Ski", "VirtualSki", TrainingType.UNKNOWN, Sport.CROSS_COUNTRY_SKIING, SubSport.VIRTUAL_ACTIVITY),
    OPEN_WATER_SWIM("OpenWaterSwim", "Open Water Swim", "OpenWaterSwim", TrainingType.SWIM, Sport.SWIMMING, SubSport.OPEN_WATER),
    PILATES("Pilates", "Pilates", "Pilates", TrainingType.WORKOUT, Sport.TRAINING, SubSport.PILATES),
    PADEL("Padel", "Padel", "Padel", TrainingType.UNKNOWN, Sport.RACKET, SubSport.PADEL),
    PICKLEBALL("Pickleball", "Pickleball", "Pickleball", TrainingType.UNKNOWN, Sport.RACKET, SubSport.PICKLEBALL),
    RACQUETBALL("Racquetball", "Racquetball", "Racquetball", TrainingType.UNKNOWN, Sport.RACKET, SubSport.RACQUETBALL),
    ROCK_CLIMBING("RockClimbing", "Rock Climbing", "RockClimbing", TrainingType.UNKNOWN, Sport.ROCK_CLIMBING, SubSport.GENERIC),
    ROLLER_SKI("RollerSki", "Roller Ski", "RollerSki", TrainingType.UNKNOWN, Sport.CROSS_COUNTRY_SKIING, SubSport.GENERIC),
    ROWING("Rowing", "Rowing", "Rowing", TrainingType.UNKNOWN, Sport.ROWING, SubSport.GENERIC),
    VIRTUAL_ROWING("VirtualRow", "Virtual Rowing", "VirtualRow", TrainingType.UNKNOWN, Sport.ROWING, SubSport.INDOOR_ROWING, setOf("VirtualRowing")),
    RUGBY("Rugby", "Rugby", "Rugby", TrainingType.UNKNOWN, Sport.RUGBY, SubSport.GENERIC),
    SAIL("Sail", "Sail", "Sail", TrainingType.UNKNOWN, Sport.SAILING, SubSport.GENERIC),
    SKATEBOARD("Skateboard", "Skateboard", "Skateboard", TrainingType.UNKNOWN, Sport.GENERIC, SubSport.GENERIC),
    SNOWBOARD("Snowboard", "Snowboard", "Snowboard", TrainingType.UNKNOWN, Sport.SNOWBOARDING, SubSport.GENERIC),
    SNOWSHOE("Snowshoe", "Snowshoe", "Snowshoe", TrainingType.UNKNOWN, Sport.SNOWSHOEING, SubSport.GENERIC),
    SOCCER("Soccer", "Soccer", "Soccer", TrainingType.UNKNOWN, Sport.SOCCER, SubSport.GENERIC),
    SQUASH("Squash", "Squash", "Squash", TrainingType.UNKNOWN, Sport.RACKET, SubSport.SQUASH),
    STAIR_STEPPER("StairStepper", "Stair-Stepper", "StairStepper", TrainingType.WORKOUT, Sport.FITNESS_EQUIPMENT, SubSport.STAIR_CLIMBING),
    STAND_UP_PADDLING("StandUpPaddling", "Stand Up Paddling", "StandUpPaddling", TrainingType.UNKNOWN, Sport.STAND_UP_PADDLEBOARDING, SubSport.GENERIC),
    SURFING("Surfing", "Surfing", "Surfing", TrainingType.UNKNOWN, Sport.SURFING, SubSport.GENERIC),
    TABLE_TENNIS("TableTennis", "Table Tennis", "TableTennis", TrainingType.UNKNOWN, Sport.RACKET, SubSport.TABLE_TENNIS),
    TENNIS("Tennis", "Tennis", "Tennis", TrainingType.UNKNOWN, Sport.TENNIS, SubSport.GENERIC),
    TRANSITION("Transition", "Transition", "Transition", TrainingType.UNKNOWN, Sport.TRANSITION, SubSport.GENERIC),
    VELOMOBILE("Velomobile", "Velomobile", "Velomobile", TrainingType.BIKE, Sport.CYCLING, SubSport.GENERIC),
    WATER_SPORT("WaterSport", "Water Sport", "WaterSport", TrainingType.UNKNOWN, Sport.GENERIC, SubSport.GENERIC),
    WHEELCHAIR("Wheelchair", "Wheelchair", "Wheelchair", TrainingType.UNKNOWN, Sport.WHEELCHAIR_PUSH_WALK, SubSport.GENERIC),
    WINDSURF("Windsurf", "Windsurf", "Windsurf", TrainingType.UNKNOWN, Sport.WINDSURFING, SubSport.GENERIC),
    WORKOUT("Workout", "Workout", "Workout", TrainingType.WORKOUT, Sport.TRAINING, SubSport.GENERIC),
    YOGA("Yoga", "Yoga", "Yoga", TrainingType.WORKOUT, Sport.TRAINING, SubSport.YOGA),
    OTHER("Other", "Other", "Other", TrainingType.UNKNOWN, Sport.GENERIC, SubSport.GENERIC),
    ;

    companion object {
        fun fromStravaValue(value: String?): StravaSportType {
            if (value.isNullOrBlank()) return OTHER
            val normalized = value.trim()
            return entries.firstOrNull { entry ->
                entry.stravaSportType.equals(normalized, ignoreCase = true) ||
                    entry.displayTitle.equals(normalized, ignoreCase = true) ||
                    entry.name.equals(normalized, ignoreCase = true) ||
                    entry.aliases.any { it.equals(normalized, ignoreCase = true) }
            } ?: OTHER
        }

        fun matchesSelectedSports(sportValue: String?, selectedSports: List<String>): Boolean {
            if (selectedSports.isEmpty()) return true
            val activitySport = fromStravaValue(sportValue)
            return selectedSports.any { selected ->
                fromStravaValue(selected) == activitySport ||
                    selected.equals(sportValue, ignoreCase = true)
            }
        }
    }
}
