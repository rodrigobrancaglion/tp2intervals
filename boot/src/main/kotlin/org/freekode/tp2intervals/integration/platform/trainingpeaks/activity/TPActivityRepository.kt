package org.freekode.tp2intervals.integration.platform.trainingpeaks.activity

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.JsonNodeFactory
import org.freekode.tp2intervals.config.log.AppLogger
import org.freekode.tp2intervals.domain.ActivityType
import org.freekode.tp2intervals.domain.BaseType
import org.freekode.tp2intervals.domain.Platform
import org.freekode.tp2intervals.domain.activity.Activity
import org.freekode.tp2intervals.integration.platform.trainingpeaks.mapper.TPWorkoutTypeMapper
import org.freekode.tp2intervals.integration.platform.trainingpeaks.user.TPUserRepository
import org.freekode.tp2intervals.integration.platform.trainingpeaks.workout.TPAttachmentService
import org.freekode.tp2intervals.integration.platform.trainingpeaks.workout.TPToWorkoutConverter
import org.freekode.tp2intervals.integration.platform.trainingpeaks.workout.TPWorkoutApiClient
import org.freekode.tp2intervals.integration.platform.trainingpeaks.workout.dto.CreateTPWorkoutRequestDTO
import org.freekode.tp2intervals.integration.platform.trainingpeaks.workout.dto.TPWorkoutCalendarDTO
import org.freekode.tp2intervals.integration.provider.activity.IActivityRepository
import org.freekode.tp2intervals.integration.utils.FitFileReader
import org.springframework.cache.annotation.CacheConfig
import org.springframework.stereotype.Repository
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs

@CacheConfig(cacheNames = ["tpActivitiesCache"])
@Repository
class TPActivityRepository(
    private val TPWorkoutApiClient: TPWorkoutApiClient,
    private val TPActivityApiClient: TPActivityApiClient,
    private val TPUserRepository: TPUserRepository,
    private val tpToWorkoutConverter: TPToWorkoutConverter,
    private val tpAttachmentService: TPAttachmentService,

    objectMapper: ObjectMapper

) : IActivityRepository {
    override fun platform() = Platform.TRAINING_PEAKS

    private val logger = AppLogger.get(this.javaClass)

    private val tpMapper = objectMapper.copy().apply {
        nodeFactory = JsonNodeFactory(false)
    }

    private data class UploadFitResult(
        val uploaded: Boolean,
        val responseBody: String? = null,
    )

    override fun saveActivities(activities: List<Activity>, types: List<BaseType>): Int {
        val athleteId = TPUserRepository.getUser().userId
        val stravaActivities = activities.filter { it.sourcePlatform == Platform.STRAVA }
        val existingTpWorkouts = if (stravaActivities.isNotEmpty()) {
            fetchExistingTpWorkoutsForRange(athleteId, stravaActivities)
        } else {
            emptyList()
        }

        var savedCount = 0
        activities.forEach { activity ->
            try {
                if (activity.sourcePlatform == Platform.STRAVA) {
                    if (saveStravaActivity(athleteId, activity, types, existingTpWorkouts)) {
                        savedCount++
                    }
                    return@forEach
                }

                if (activity.resource != null) {
                    // Rouvy (or other source) has a .fit file — upload it directly to TP
                    if (uploadDirectFit(athleteId, activity).uploaded) {
                        savedCount++
                    }
                } else {
                    // No .fit: update RPE/Feel on an existing TP workout
                    val workoutDTO = TPWorkoutApiClient.getWorkout(athleteId, activity.workoutId)
                    val newActivityDTO = tpToWorkoutConverter.convertToPutRequest(activity, workoutDTO, types)
                    sendUpdateRequest(athleteId, newActivityDTO)
                    savedCount++
                }
            } catch (e: Exception) {
                logger.errorL3In("TrainingPeaks - Error saving activity ${activity.workoutId} : ${e.message}", e)
            }
        }
        return savedCount
    }

    private fun fetchExistingTpWorkoutsForRange(athleteId: String, activities: List<Activity>): List<TPWorkoutCalendarDTO> {
        val dates = activities.mapNotNull { it.startedAt?.toLocalDate() }
        if (dates.isEmpty()) return emptyList()

        val minDate = dates.min()
        val maxDate = dates.max()
        return try {
            TPWorkoutApiClient.getWorkouts(athleteId, minDate.toString(), maxDate.toString())
        } catch (e: Exception) {
            logger.warnL3In("Could not fetch existing TP workouts for duplicate check: ${e.message}")
            emptyList()
        }
    }

    private fun saveStravaActivity(
        athleteId: String,
        activity: Activity,
        types: List<BaseType>,
        existingTpWorkouts: List<TPWorkoutCalendarDTO>,
    ): Boolean {
        if (isStravaDuplicate(activity, existingTpWorkouts)) {
            logger.infoL3In("Strava activity ${activity.workoutId} (${activity.title}) already exists in TrainingPeaks, skipping")
            return false
        }

        if (activity.resource != null) {
            val uploadResult = uploadDirectFit(athleteId, activity)
            if (uploadResult.uploaded) {
                updateUploadedStravaMetadata(athleteId, activity, types, uploadResult.responseBody, existingTpWorkouts)
                return true
            }
            return false
        } else {
            val (workoutTypeValueId, workoutSubTypeId) = TPWorkoutTypeMapper.mapStravaSportToTpType(
                activity.sportType,
                activity.type,
            )
            val description = buildStravaDescription(null, activity.description, activity.externalId)
            val createRequest = CreateTPWorkoutRequestDTO.fromManualActivity(
                athleteId = athleteId,
                activity = activity,
                types = types,
                workoutTypeValueId = workoutTypeValueId,
                workoutSubTypeId = workoutSubTypeId,
                description = description,
            )

            logger.infoL3In("Creating manual Strava workout in TrainingPeaks: workoutId=${activity.workoutId}, type=$workoutTypeValueId, name=${createRequest.title}")
            TPWorkoutApiClient.createAndPlanWorkout(athleteId, createRequest)
            logger.infoL3In("Created manual Strava workout in TrainingPeaks: ${createRequest.title}")
            return true
        }
    }

    private fun isStravaDuplicate(activity: Activity, existingTpWorkouts: List<TPWorkoutCalendarDTO>): Boolean {
        val activityDate = activity.startedAt?.toLocalDate()
        return existingTpWorkouts.any { existing ->
            if (containsExternalId(existing.description, activity.externalId)) {
                return@any true
            }

            val isCompleted = existing.totalTime != null ||
                (existing.tssSource != null && existing.tssSource != 0) ||
                existing.completed == true

            if (!isCompleted || activityDate == null || existing.workoutDay.toLocalDate() != activityDate) {
                return@any false
            }

            val sameTitle = !activity.title.isNullOrBlank() && existing.title == activity.title
            sameTitle || startTimeMatches(existing.startTime, activity.startedAt)
        }
    }

    private fun updateUploadedStravaMetadata(
        athleteId: String,
        activity: Activity,
        types: List<BaseType>,
        uploadResponseBody: String?,
        existingTpWorkouts: List<TPWorkoutCalendarDTO>,
    ) {
        try {
            val targetWorkout = resolveUploadedWorkout(athleteId, activity, uploadResponseBody, existingTpWorkouts)
            if (targetWorkout == null) {
                logger.debugL3In("TrainingPeaks - Uploaded FIT for Strava ${activity.workoutId}, could not resolve workout for metadata update")
                return
            }

            val isNewUnplanned = targetWorkout.totalTimePlanned == null &&
                targetWorkout.tssPlanned == null &&
                existingTpWorkouts.none { it.workoutId == targetWorkout.workoutId }

            if ((isNewUnplanned || targetWorkout.title.isNullOrBlank()) && !activity.title.isNullOrBlank()) {
                targetWorkout.title = activity.title
            }

            val updatedDescription = buildStravaDescription(
                existingDescription = if (isNewUnplanned) null else targetWorkout.description,
                stravaDescription = activity.description,
                externalId = activity.externalId,
            )
            if (!updatedDescription.isNullOrBlank()) {
                targetWorkout.description = updatedDescription
            }

            if (types.contains(ActivityType.RPE) && activity.rpe != null) {
                targetWorkout.rpe = activity.rpe
            }

            val structureJsonString = targetWorkout.structure?.let { tpMapper.writeValueAsString(it) }
            val requestDTO = org.freekode.tp2intervals.integration.platform.trainingpeaks.workout.dto.TPActivityRequestDTO(
                targetWorkout,
                structureJsonString,
            )
            sendUpdateRequest(athleteId, requestDTO)
            logger.infoL3In("TrainingPeaks - Updated metadata for uploaded Strava activity ${activity.workoutId} (tpWorkoutId=${targetWorkout.workoutId})")
        } catch (e: Exception) {
            logger.warnL3In("TrainingPeaks - Uploaded FIT for Strava ${activity.workoutId}, but failed updating metadata: ${e.message}")
        }
    }

    private fun resolveUploadedWorkout(
        athleteId: String,
        activity: Activity,
        uploadResponseBody: String?,
        existingTpWorkouts: List<TPWorkoutCalendarDTO>,
    ): TPWorkoutCalendarDTO? {
        val uploadedId = extractWorkoutIdFromUploadResponse(uploadResponseBody)
        if (uploadedId != null) {
            return TPWorkoutApiClient.getWorkout(athleteId, uploadedId)
        }

        val workoutDay = (activity.startedAt?.toLocalDate() ?: LocalDate.now()).toString()
        val workoutsOnDay = TPWorkoutApiClient.getWorkouts(athleteId, workoutDay, workoutDay)
        val existingIds = existingTpWorkouts.map { it.workoutId }.toSet()

        val newlyCreated = workoutsOnDay.filter { it.workoutId !in existingIds }
        return newlyCreated.firstOrNull { startTimeMatches(it.startTime, activity.startedAt) }
            ?: newlyCreated.firstOrNull { it.totalTime != null || (it.tssSource != null && it.tssSource != 0) }
            ?: newlyCreated.firstOrNull()
            ?: workoutsOnDay.firstOrNull { startTimeMatches(it.startTime, activity.startedAt) }
    }

    private fun extractWorkoutIdFromUploadResponse(responseBody: String?): Long? {
        if (responseBody.isNullOrBlank()) return null
        return try {
            val node = tpMapper.readTree(responseBody)
            when {
                node.isObject -> {
                    node.get("workoutId")?.asLong()?.takeIf { it > 0 }
                        ?: node.get("id")?.asLong()?.takeIf { it > 0 }
                        ?: node.get("workoutIds")?.firstOrNull()?.asLong()?.takeIf { it > 0 }
                }
                node.isArray -> {
                    val first = node.firstOrNull()
                    first?.get("workoutId")?.asLong()?.takeIf { it > 0 }
                        ?: first?.asLong()?.takeIf { it > 0 }
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun startTimeMatches(tpStartTime: String?, activityStartedAt: LocalDateTime?): Boolean {
        if (tpStartTime.isNullOrBlank() || activityStartedAt == null) return false
        return try {
            val parsed = LocalDateTime.parse(tpStartTime.trim().removeSuffix("Z"))
            abs(Duration.between(parsed, activityStartedAt).seconds) <= 120
        } catch (_: Exception) {
            false
        }
    }

    private fun containsExternalId(description: String?, externalId: String?): Boolean {
        if (description.isNullOrBlank() || externalId.isNullOrBlank()) return false
        val pattern = Regex("""(^|[\s=])${Regex.escape(externalId)}($|\s)""")
        return pattern.containsMatchIn(description)
    }

    private fun buildStravaDescription(
        existingDescription: String?,
        stravaDescription: String?,
        externalId: String?,
    ): String? {
        val parts = mutableListOf<String>()
        if (!existingDescription.isNullOrBlank()) {
            parts.add(existingDescription.trim())
        }
        if (!stravaDescription.isNullOrBlank() && existingDescription?.contains(stravaDescription.trim()) != true) {
            parts.add(stravaDescription.trim())
        }
        if (!externalId.isNullOrBlank() && !containsExternalId(existingDescription, externalId)) {
            parts.add("//////////\nstravaId=$externalId")
        }
        return if (parts.isEmpty()) null else parts.joinToString("\n\n")
    }

    private fun sendUpdateRequest(
        athleteId: String,
        requestDTO: org.freekode.tp2intervals.integration.platform.trainingpeaks.workout.dto.TPActivityRequestDTO,
    ) {
        val jsonString = tpMapper.writeValueAsString(requestDTO)
        val finalJson = jsonString.replace(".0,", ",").replace(".0]", "]")
        TPActivityApiClient.updateActivity(athleteId, requestDTO.workoutId, finalJson)
    }

    private fun uploadDirectFit(userId: String, activity: Activity): UploadFitResult {
        val fileName = activity.fileName ?: "activity_${activity.workoutId}.fit"

        // 1. Format date as yyyy-MM-dd
        val workoutDay = activity.startedAt?.toLocalDate()?.toString() ?: LocalDate.now().toString()

        // 2. Build upload request object
        val uploadRequest = TPUploadRequest(
            workoutDay = workoutDay,
            data = activity.resource.toString(),
            fileName = fileName,
            uploadClient = "TP Web App"
        )

        logger.infoL3In("Uploading JSON Base64 to TrainingPeaks: fileName=$fileName")

        return try {
            val response = TPActivityApiClient.uploadActivity(userId, uploadRequest)
            logger.infoL3In("TrainingPeaks - Successfully uploaded activity")
            UploadFitResult(uploaded = true, responseBody = response.body)
        } catch (e: Exception) {
            if (e.message?.contains("File has already been uploaded") == true) {
                logger.infoL3In("TrainingPeaks - Activity already uploaded: $fileName")
            } else {
                logger.errorL3In("TrainingPeaks - Error uploading: ${e.message}", e)
            }
            UploadFitResult(uploaded = false, responseBody = null)
        }
    }

    override fun getActivities(startDate: LocalDate, endDate: LocalDate): List<Activity> {
        val userId = TPUserRepository.getUser().userId
        val tpWorkouts = TPWorkoutApiClient.getWorkouts(userId, startDate.toString(), endDate.toString())

        val activities = tpWorkouts
            .filter { it.hasValidActitivy() }
            .map { workout ->
                val activity = tpToWorkoutConverter.toActivityDomain(workout)

                // Try to populate the FIT file resource for upload to ICU
                val attachments = tpAttachmentService.getAttachments(userId, workout.workoutId)
                val attachment = attachments.firstOrNull()

                if (attachment != null) {
                    // Decode the Base64 FIT content and read device product name
                    val fitBytes = java.util.Base64.getDecoder().decode(attachment.content)
                    val isGzipped = attachment.name.endsWith(".gz")
                    val deviceProductName = FitFileReader.readProductName(fitBytes, isGzipped)

                    activity.copy(resource = attachment.content, fileName = attachment.name, deviceProductName = deviceProductName)
                } else {
                    activity
                }
            }

        return activities
    }
}
