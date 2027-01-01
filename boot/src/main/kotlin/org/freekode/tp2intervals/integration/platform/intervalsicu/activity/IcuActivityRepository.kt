package org.freekode.tp2intervals.integration.platform.intervalsicu.activity

import org.freekode.tp2intervals.config.log.AppLogger
import org.freekode.tp2intervals.domain.ActivityType
import org.freekode.tp2intervals.domain.BaseType
import org.freekode.tp2intervals.domain.ExternalData
import org.freekode.tp2intervals.domain.Platform
import org.freekode.tp2intervals.domain.activity.Activity
import org.freekode.tp2intervals.integration.platform.intervalsicu.activity.dto.IcuActivity
import org.freekode.tp2intervals.integration.platform.intervalsicu.activity.dto.IcuActivityResponse
import org.freekode.tp2intervals.integration.platform.intervalsicu.activity.dto.IcuActivityUpdateDTO
import org.freekode.tp2intervals.integration.platform.intervalsicu.activity.dto.IcuManualActivityRequestDTO
import org.freekode.tp2intervals.integration.platform.intervalsicu.activity.dto.IcuNewActivityMsg
import org.freekode.tp2intervals.integration.platform.intervalsicu.configuration.IcuConfigurationRepository
import org.freekode.tp2intervals.integration.platform.intervalsicu.workout.IcuWorkoutRepository
import org.freekode.tp2intervals.integration.provider.activity.IActivityRepository
import org.springframework.stereotype.Repository
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.*

@Repository
class IcuActivityRepository(
    private val icuActivityApiClient: IcuActivityApiClient,
    private val icuConfigurationRepository: IcuConfigurationRepository,
    private val icuWorkoutRepository: IcuWorkoutRepository
) : IActivityRepository {
    private val logger = AppLogger.get(this.javaClass)

    override fun platform() = Platform.INTERVALS

    override fun saveActivities(activities: List<Activity>, types: List<BaseType>): Int {
        val stravaActivities = activities.filter { it.sourcePlatform == Platform.STRAVA }
        val existingIcuActivities = if (stravaActivities.isNotEmpty()) {
            fetchExistingIcuActivitiesForRange(stravaActivities)
        } else {
            emptyList()
        }

        var savedCount = 0
        activities.forEach { activity ->
            try {
                if (activity.sourcePlatform == Platform.STRAVA) {
                    if (saveStravaActivity(activity, types, existingIcuActivities)) {
                        savedCount++
                    }
                    return@forEach
                }

                var activityId = ""
                if (activity.resource != null) {
                    // Upload .fit file to create a full activity in ICU
                    val response = createActivity(activity)
                    if (response != null) {
                        removeDuplicateWorkouts(response, activity, types)
                        activityId = response.id
                        savedCount++
                    }
                } else {
                    // No .fit available: update RPE/FEEL only if the activity already exists in ICU
                    updateActivity(activity, types)
                    activityId = activity.workoutId.toString()
                    savedCount++
                }

                saveComments(activityId, activity)
            } catch (e: Exception) {
                logger.errorL3In("Intervals - Error saving activity ${activity.workoutId} : ${e.message}", e)
            }
        }
        return savedCount
    }

    private fun fetchExistingIcuActivitiesForRange(activities: List<Activity>): List<IcuActivity> {
        val dates = activities.mapNotNull { it.startedAt?.toLocalDate() }
        if (dates.isEmpty()) return emptyList()

        val athleteId = icuConfigurationRepository.getConfiguration().athleteId
        val minDate = dates.min()
        val maxDate = dates.max()
        return try {
            icuActivityApiClient.getActivities(
                athleteId,
                minDate.atStartOfDay().toString(),
                maxDate.atStartOfDay().plusDays(1).minusSeconds(1).toString()
            )
        } catch (e: Exception) {
            logger.warnL3In("Could not fetch existing ICU activities for duplicate check: ${e.message}")
            emptyList()
        }
    }

    private fun saveStravaActivity(
        activity: Activity,
        types: List<BaseType>,
        existingIcuActivities: List<IcuActivity>,
    ): Boolean {
        val isDuplicate = existingIcuActivities.any { existing ->
            (activity.externalId != null && existing.external_id == activity.externalId) ||
                (existing.start_date_local != null &&
                    activity.startedAt != null &&
                    existing.start_date_local == activity.startedAt &&
                    existing.name == activity.title)
        }
        if (isDuplicate) {
            logger.infoL3In("Strava activity ${activity.workoutId} (${activity.title}) already exists in ICU, skipping")
            return false
        }

        val athleteId = icuConfigurationRepository.getConfiguration().athleteId
        val rpeToSave = if (types.contains(ActivityType.RPE)) activity.rpe else null

        if (activity.resource != null) {
            val fitBytes = Base64.getDecoder().decode(activity.resource)
            val fileName = activity.fileName ?: "${activity.workoutId}.fit"
            val multipart = ByteArrayMultipartFile(fitBytes, fileName)
            val name = activity.title ?: "Strava Activity ${activity.workoutId}"
            val description = activity.description ?: ""

            logger.infoL3In("Creating Strava activity in ICU via .fit upload: workoutId=${activity.workoutId}, type=${activity.sportType}, name=$name")
            val response = icuActivityApiClient.createActivityFromFile(
                athleteId,
                name,
                description,
                activity.externalId,
                multipart
            )

            icuActivityApiClient.updateActivityFields(
                response.id,
                IcuActivityUpdateDTO(
                    name = name,
                    description = activity.description,
                    type = activity.sportType,
                    trainer = activity.metrics?.trainer,
                    commute = activity.metrics?.commute,
                    icu_rpe = rpeToSave,
                    external_id = activity.externalId,
                )
            )
            logger.infoL3In("Created Strava activity in ICU: id=${response.id}")
        } else {
            val startLocal = (activity.startedAt ?: java.time.LocalDateTime.now())
                .format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
            val manualRequest = IcuManualActivityRequestDTO(
                start_date_local = startLocal,
                type = activity.sportType ?: "Other",
                name = activity.title ?: "Strava Activity ${activity.workoutId}",
                description = activity.description,
                moving_time = activity.metrics?.movingTimeSeconds,
                elapsed_time = activity.metrics?.elapsedTimeSeconds,
                distance = activity.metrics?.distanceMeters,
                total_elevation_gain = activity.metrics?.totalElevationGainMeters,
                average_heartrate = activity.metrics?.averageHeartrate,
                max_heartrate = activity.metrics?.maxHeartrate,
                icu_average_watts = activity.metrics?.averageWatts,
                average_cadence = activity.metrics?.averageCadence,
                calories = activity.metrics?.calories,
                trainer = activity.metrics?.trainer,
                commute = activity.metrics?.commute,
                icu_rpe = rpeToSave,
                external_id = activity.externalId,
            )

            logger.infoL3In("Creating manual Strava activity in ICU via JSON: workoutId=${activity.workoutId}, type=${manualRequest.type}, name=${manualRequest.name}")
            val response = icuActivityApiClient.createManualActivity(athleteId, manualRequest)
            logger.infoL3In("Created manual Strava activity in ICU: id=${response.id}")
        }
        return true
    }

    private fun saveComments(activityId: String, activity: Activity) {
        activity.workoutComments.forEach { activityComment ->
            if (!activityComment.comment.isNullOrEmpty()) {
                try {
                    icuActivityApiClient.saveComment(activityId,IcuNewActivityMsg(content = activityComment.comment))
                    logger.infoL4In("Comment saved for activity $activityId")
                } catch (e: Exception) {
                    logger.errorL4In("Error saving comment for activity $activityId : ${e.message}")
                }
            }
        }
    }

    private fun createActivity(activity: Activity): IcuActivityResponse? {
        val athleteId = icuConfigurationRepository.getConfiguration().athleteId

        val fitBytes = Base64.getDecoder().decode(activity.resource)
        val fileName = activity.fileName ?: "${activity.workoutId}.fit"
        val multipart = ByteArrayMultipartFile(fitBytes, fileName)
        val name = activity.description ?: activity.title ?: "" // Keep original workout name
        val description = activity.title ?: "Activity ${activity.workoutId}" // If activity is from ROUVY - put route name in description

        logger.infoL3In("Creating activity in ICU via .fit upload: workoutId=${activity.workoutId}, fileName=$fileName, name=$name")
        return try {
            val response = icuActivityApiClient.createActivity(athleteId, name, description, multipart)
            response
        } catch (e: Exception) {
            logger.errorL3In("Error with direct FIT upload for $name: ${e.message}")
            null
        }
    }

    private fun updateActivity(activity: Activity, types: List<BaseType>) {
        val newActivityDTO = IcuToActivityConverter().toDTO(activity, types)
        icuActivityApiClient.updateActivity(activity.workoutId.toString(), newActivityDTO)
    }

    private fun removeDuplicateWorkouts(response: IcuActivityResponse, activity: Activity, types: List<BaseType>){
        val startedAt = activity.startedAt?.toLocalDate() ?: LocalDate.now()
        val workouts = icuWorkoutRepository.getWorkouts(startedAt, startedAt)

        val originalWorkout = workouts.firstOrNull { event ->
            val externalData = ExternalData.empty().fromSimpleString(event.description ?: "")
            externalData.trainingPeaksId == activity.workoutId.toString()
        }

        val fitWorkout = workouts.firstOrNull { event ->
            val externalData = ExternalData.empty().fromSimpleString(event.description ?: "")
            externalData.trainingPeaksId == null && event.id != originalWorkout?.id
        }

        if (originalWorkout != null && originalWorkout.id != null) {
            logger.infoL3In("Original workout: workoutId=${originalWorkout.id}, name=${originalWorkout.name}")
            val activityCompleted = Activity(originalWorkout.id, activity.rpe, activity.feel)
            val activityToUpdate = IcuToActivityConverter().toDTO(activityCompleted, types)
            icuActivityApiClient.updateActivity(response.id, activityToUpdate)
        }
        if (fitWorkout != null && fitWorkout.id != null) {
            logger.infoL3In("Fit workout (to delete): workoutId=${fitWorkout.id}, name=${fitWorkout.name}")
            icuWorkoutRepository.deleteEvent(fitWorkout.id)
        }
    }

    override fun getActivities(startDate: LocalDate, endDate: LocalDate): List<Activity> {
        val activities =
            icuActivityApiClient.getActivities(
                icuConfigurationRepository.getConfiguration().athleteId,
                startDate.atStartOfDay().toString(),
                endDate.atStartOfDay().plusDays(1).minusSeconds(1).toString()
            )

        val workoutsMap = icuWorkoutRepository.getWorkoutsFromCalendar(startDate, endDate)
            .associateBy { it.id }

        return activities
            .map {
                val pairedWorkout = workoutsMap[it.paired_event_id]
                IcuToActivityConverter().toDomain(it, pairedWorkout)
            }
    }
}
