package org.freekode.tp2intervals.integration.platform.strava.activity

import org.freekode.tp2intervals.config.log.AppLogger
import org.freekode.tp2intervals.domain.BaseType
import org.freekode.tp2intervals.domain.Platform
import org.freekode.tp2intervals.domain.activity.Activity
import org.freekode.tp2intervals.domain.activity.ActivityMetrics
import org.freekode.tp2intervals.integration.platform.intervalsicu.activity.ByteArrayMultipartFile
import org.freekode.tp2intervals.integration.platform.strava.activity.dto.StravaActivityResponseDTO
import org.freekode.tp2intervals.integration.provider.activity.IActivityRepository
import org.springframework.stereotype.Repository
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.*
import kotlin.math.roundToInt

/**
 * Repository that handles reading executed activities from Strava and uploading activities to Strava.
 */
@Repository
class StravaActivityRepository(
    private val stravaActivityUploadClient: StravaActivityUploadClient,
    private val stravaActivityApiClient: StravaActivityApiClient,
) : IActivityRepository {

    private val logger = AppLogger.get(this.javaClass)
    private val maxPollAttempts = 10
    private val pollIntervalMs = 2000L
    private val pageSize = 200

    override fun platform() = Platform.STRAVA

    override fun saveActivities(activities: List<Activity>, types: List<BaseType>): Int {
        var savedCount = 0
        activities.forEach { activity ->
            try {
                if (activity.resource == null) {
                    logger.infoL3In("No FIT file for activity workoutId=${activity.workoutId}, skipping Strava upload")
                    return@forEach
                }
                if (uploadToStrava(activity)) {
                    savedCount++
                }
            } catch (e: Exception) {
                logger.errorL3In("Strava - Error uploading activity ${activity.workoutId} : ${e.message}", e)
            }
        }
        return savedCount
    }

    private fun uploadToStrava(activity: Activity): Boolean {
        val fitBytes = Base64.getDecoder().decode(activity.resource)
        val fileName = activity.fileName ?: "${activity.workoutId}.fit.gz"
        val originalTitle = activity.title ?: "Activity ${activity.workoutId}"
        val dataType = if (fileName.endsWith(".gz")) "fit.gz" else "fit"
        val multipart = ByteArrayMultipartFile(fitBytes, fileName)

        logger.infoL3In("Uploading: workoutId=${activity.workoutId}, fileName=$fileName, dataType=$dataType, device=${activity.deviceProductName}, description=$originalTitle")

        val uploadResponse = stravaActivityUploadClient.createUpload(
            file = multipart,
            dataType = dataType,
            name = originalTitle,
            description = activity.description,
            externalId = activity.workoutId.toString(),
        )

        logger.infoL3In("Upload queued: uploadId=${uploadResponse.id}, status=${uploadResponse.status}")
        return pollUntilComplete(uploadResponse.id, activity.workoutId)
    }

    private fun pollUntilComplete(uploadId: Long, workoutId: Long): Boolean {
        repeat(maxPollAttempts) { attempt ->
            Thread.sleep(pollIntervalMs)
            val status = stravaActivityUploadClient.getUploadStatus(uploadId)
            logger.infoL3In("Upload poll attempt=${attempt + 1}: status=${status.status}, activity_id=${status.activity_id}")

            if (!status.error.isNullOrBlank()) {
                if (status.error.contains("duplicate", ignoreCase = true)) {
                    logger.infoL3In("Activity workoutId=$workoutId already exists on Strava (duplicate), skipping")
                } else {
                    logger.errorL3In("Upload error for uploadId=$uploadId: ${status.error}")
                }
                return false
            }
            if (status.activity_id != null) {
                logger.infoL3In("Activity created successfully: activity_id=${status.activity_id}")
                return true
            }
        }
        logger.warnL3In("Upload polling timed out for uploadId=$uploadId after $maxPollAttempts attempts")
        return false
    }

    override fun getActivities(startDate: LocalDate, endDate: LocalDate): List<Activity> =
        getActivities(startDate, endDate, emptyList())

    override fun getActivities(startDate: LocalDate, endDate: LocalDate, sportTypes: List<String>): List<Activity> {
        val afterEpoch = startDate.minusDays(1).atStartOfDay(ZoneOffset.UTC).toEpochSecond()
        val beforeEpoch = endDate.plusDays(2).atStartOfDay(ZoneOffset.UTC).toEpochSecond()

        val summaries = fetchAllSummaries(afterEpoch, beforeEpoch)
        val filtered = summaries.filter { summary ->
            val activityDate = summary.parsedStartDateLocal().toLocalDate()
            !activityDate.isBefore(startDate) &&
                !activityDate.isAfter(endDate) &&
                StravaSportType.matchesSelectedSports(summary.resolvedSportType(), sportTypes)
        }

        logger.infoL2In("Strava: found ${summaries.size} activities in window, ${filtered.size} match date range [$startDate, $endDate] and sports filter")

        return filtered.mapNotNull { summary ->
            try {
                toDomainActivity(summary)
            } catch (e: Exception) {
                logger.errorL3In("Strava - Error fetching details/streams for activity ${summary.id}: ${e.message}", e)
                null
            }
        }
    }

    private fun fetchAllSummaries(afterEpoch: Long, beforeEpoch: Long): List<StravaActivityResponseDTO> {
        val all = mutableListOf<StravaActivityResponseDTO>()
        var page = 1
        while (true) {
            val batch = stravaActivityApiClient.getAthleteActivities(afterEpoch, beforeEpoch, page, pageSize)
            all.addAll(batch)
            if (batch.size < pageSize) {
                break
            }
            page++
        }
        return all
    }

    private fun toDomainActivity(summary: StravaActivityResponseDTO): Activity {
        val detailed = stravaActivityApiClient.getActivityById(summary.id)
        val rawSport = detailed?.sport_type ?: detailed?.type ?: summary.resolvedSportType()
        val sportType = StravaSportType.fromStravaValue(rawSport)
        val startedAt = (detailed?.start_date_local ?: summary.start_date_local).let {
            StravaActivityResponseDTO.parseStravaLocalDateTime(it)
        }
        val startInstant = StravaActivityResponseDTO.parseStravaUtcInstant(
            detailed?.start_date ?: summary.start_date,
            startedAt
        )

        val streams = if (detailed?.manual == true) {
            null
        } else {
            try {
                stravaActivityApiClient.getActivityStreams(summary.id)
            } catch (e: Exception) {
                logger.debugL3In("No streams available for Strava activity ${summary.id}: ${e.message}")
                null
            }
        }

        val fitBytes = if (detailed != null) {
            StravaFitFileBuilder.buildFitBytes(detailed, streams, sportType)
        } else {
            null
        }

        val calories = detailed?.calories?.roundToInt() ?: detailed?.kilojoules?.roundToInt()
        val metrics = ActivityMetrics(
            movingTimeSeconds = detailed?.moving_time ?: summary.moving_time,
            elapsedTimeSeconds = detailed?.elapsed_time ?: summary.elapsed_time,
            distanceMeters = detailed?.distance ?: summary.distance,
            totalElevationGainMeters = detailed?.total_elevation_gain ?: summary.total_elevation_gain,
            averageHeartrate = detailed?.average_heartrate,
            maxHeartrate = detailed?.max_heartrate?.roundToInt(),
            averageWatts = detailed?.average_watts,
            weightedAverageWatts = detailed?.weighted_average_watts,
            maxWatts = detailed?.max_watts,
            averageCadence = detailed?.average_cadence,
            averageSpeed = detailed?.average_speed,
            maxSpeed = detailed?.max_speed,
            calories = calories,
            averageTemp = detailed?.average_temp,
            trainer = detailed?.trainer ?: summary.trainer,
            commute = detailed?.commute ?: summary.commute,
            startDateUtc = startInstant,
        )

        return Activity(
            workoutId = summary.id,
            startedAt = startedAt,
            type = sportType.trainingType,
            title = detailed?.name ?: summary.name,
            description = detailed?.description,
            resource = fitBytes?.let { Base64.getEncoder().encodeToString(it) },
            fileName = fitBytes?.let { "${summary.id}.fit" },
            rpe = detailed?.perceived_exertion?.roundToInt(),
            feel = null,
            deviceProductName = detailed?.device_name,
            sourcePlatform = Platform.STRAVA,
            externalId = "strava_${summary.id}",
            sportType = sportType.icuType,
            metrics = metrics,
        )
    }
}
