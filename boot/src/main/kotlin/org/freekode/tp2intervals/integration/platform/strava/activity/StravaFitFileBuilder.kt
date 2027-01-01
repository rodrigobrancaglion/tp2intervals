package org.freekode.tp2intervals.integration.platform.strava.activity

import com.garmin.fit.ActivityMesg
import com.garmin.fit.DateTime
import com.garmin.fit.Event
import com.garmin.fit.EventMesg
import com.garmin.fit.EventType
import com.garmin.fit.File
import com.garmin.fit.FileEncoder
import com.garmin.fit.FileIdMesg
import com.garmin.fit.Fit
import com.garmin.fit.LapMesg
import com.garmin.fit.Manufacturer
import com.garmin.fit.RecordMesg
import com.garmin.fit.SessionMesg
import com.garmin.fit.SessionTrigger
import org.freekode.tp2intervals.config.log.AppLogger
import org.freekode.tp2intervals.integration.platform.strava.activity.dto.StravaActivityResponseDTO
import org.freekode.tp2intervals.integration.platform.strava.activity.dto.StravaDetailedActivityDTO
import org.freekode.tp2intervals.integration.platform.strava.activity.dto.StravaStreamDTO
import java.nio.file.Files
import java.time.Instant
import kotlin.math.roundToInt

/**
 * Builds a Garmin FIT binary file from Strava detailed activity metadata and time-series streams.
 */
object StravaFitFileBuilder {

    private val logger = AppLogger.get(this.javaClass)
    private const val SEMICIRCLE_FACTOR = 2147483648.0 / 180.0

    fun buildFitBytes(
        activity: StravaDetailedActivityDTO,
        streams: Map<String, StravaStreamDTO>?,
        sportType: StravaSportType,
    ): ByteArray? {
        val timeData = streams?.get("time")?.data
        if (timeData.isNullOrEmpty()) {
            return null
        }

        val fallbackLocal = activity.start_date_local?.let {
            StravaActivityResponseDTO.parseStravaLocalDateTime(it)
        } ?: java.time.LocalDateTime.now()
        val startInstant = StravaActivityResponseDTO.parseStravaUtcInstant(activity.start_date, fallbackLocal)

        val latLngData = streams["latlng"]?.data
        val distanceData = streams["distance"]?.data
        val altitudeData = streams["altitude"]?.data
        val speedData = streams["velocity_smooth"]?.data
        val hrData = streams["heartrate"]?.data
        val cadenceData = streams["cadence"]?.data
        val wattsData = streams["watts"]?.data
        val tempData = streams["temp"]?.data

        val lastOffsetSec = (timeData.lastOrNull() as? Number)?.toLong()
            ?: activity.elapsed_time?.toLong()
            ?: activity.moving_time?.toLong()
            ?: 0L
        val endInstant = startInstant.plusSeconds(lastOffsetSec.coerceAtLeast(0L))

        val tempFile = Files.createTempFile("strava-${activity.id}-", ".fit").toFile()
        return try {
            val encoder = FileEncoder(tempFile, Fit.ProtocolVersion.V2_0)

            val fileId = FileIdMesg().apply {
                setType(File.ACTIVITY)
                setManufacturer(Manufacturer.DEVELOPMENT)
                setProduct(0)
                setTimeCreated(DateTime(startInstant))
                if (!activity.device_name.isNullOrBlank()) {
                    setProductName(activity.device_name.take(20))
                }
            }
            encoder.write(fileId)

            encoder.write(EventMesg().apply {
                setTimestamp(DateTime(startInstant))
                setEvent(Event.TIMER)
                setEventType(EventType.START)
            })

            for (i in timeData.indices) {
                val offsetSec = (timeData[i] as? Number)?.toLong() ?: continue
                val record = RecordMesg().apply {
                    setTimestamp(DateTime(startInstant.plusSeconds(offsetSec.coerceAtLeast(0L))))
                }

                val latLng = latLngData?.getOrNull(i) as? List<*>
                if (latLng != null && latLng.size >= 2) {
                    val lat = (latLng[0] as? Number)?.toDouble()
                    val lng = (latLng[1] as? Number)?.toDouble()
                    if (lat != null && lng != null) {
                        record.setPositionLat((lat * SEMICIRCLE_FACTOR).roundToInt())
                        record.setPositionLong((lng * SEMICIRCLE_FACTOR).roundToInt())
                    }
                }

                (distanceData?.getOrNull(i) as? Number)?.toFloat()?.let { record.setDistance(it) }
                (altitudeData?.getOrNull(i) as? Number)?.toFloat()?.let {
                    record.setAltitude(it)
                    record.setEnhancedAltitude(it)
                }
                (speedData?.getOrNull(i) as? Number)?.toFloat()?.let {
                    record.setSpeed(it)
                    record.setEnhancedSpeed(it)
                }
                (hrData?.getOrNull(i) as? Number)?.toInt()?.let {
                    record.setHeartRate(it.coerceIn(0, 255).toShort())
                }
                (cadenceData?.getOrNull(i) as? Number)?.toInt()?.let {
                    record.setCadence(it.coerceIn(0, 254).toShort())
                }
                (wattsData?.getOrNull(i) as? Number)?.toInt()?.let {
                    record.setPower(it.coerceIn(0, 65535))
                }
                (tempData?.getOrNull(i) as? Number)?.toInt()?.let {
                    record.setTemperature(it.coerceIn(-128, 127).toByte())
                }

                encoder.write(record)
            }

            encoder.write(EventMesg().apply {
                setTimestamp(DateTime(endInstant))
                setEvent(Event.TIMER)
                setEventType(EventType.STOP_ALL)
            })

            writeLaps(encoder, activity, sportType, startInstant, endInstant)
            writeSession(encoder, activity, sportType, startInstant, endInstant, lastOffsetSec)

            val timerTimeSec = (activity.moving_time ?: activity.elapsed_time ?: lastOffsetSec.toInt()).toFloat()
            encoder.write(ActivityMesg().apply {
                setTimestamp(DateTime(endInstant))
                setTotalTimerTime(timerTimeSec)
                setNumSessions(1)
                setType(com.garmin.fit.Activity.MANUAL)
                setEvent(Event.ACTIVITY)
                setEventType(EventType.STOP)
            })

            encoder.close()
            Files.readAllBytes(tempFile.toPath())
        } catch (e: Exception) {
            logger.warnL3In("Failed to build FIT file for Strava activity ${activity.id}: ${e.message}")
            null
        } finally {
            tempFile.delete()
        }
    }

    private fun writeLaps(
        encoder: FileEncoder,
        activity: StravaDetailedActivityDTO,
        sportType: StravaSportType,
        startInstant: Instant,
        endInstant: Instant,
    ) {
        if (activity.laps.isNotEmpty()) {
            activity.laps.forEachIndexed { idx, lap ->
                val lapStart = lap.start_date?.let {
                    StravaActivityResponseDTO.parseStravaUtcInstant(it, java.time.LocalDateTime.now())
                } ?: startInstant
                val lapElapsed = (lap.elapsed_time ?: lap.moving_time ?: 0).toFloat()
                val lapEnd = lapStart.plusSeconds(lapElapsed.toLong().coerceAtLeast(0L))

                encoder.write(LapMesg().apply {
                    setMessageIndex(idx)
                    setStartTime(DateTime(lapStart))
                    setTimestamp(DateTime(lapEnd))
                    setEvent(Event.LAP)
                    setEventType(EventType.STOP)
                    setSport(sportType.fitSport)
                    setSubSport(sportType.fitSubSport)
                    setTotalElapsedTime(lapElapsed)
                    setTotalTimerTime((lap.moving_time ?: lap.elapsed_time ?: 0).toFloat())
                    lap.distance?.toFloat()?.let { setTotalDistance(it) }
                    lap.total_elevation_gain?.roundToInt()?.coerceAtLeast(0)?.let { setTotalAscent(it) }
                    lap.average_heartrate?.roundToInt()?.let { setAvgHeartRate(it.coerceIn(0, 255).toShort()) }
                    lap.max_heartrate?.roundToInt()?.let { setMaxHeartRate(it.coerceIn(0, 255).toShort()) }
                    lap.average_watts?.roundToInt()?.let { setAvgPower(it.coerceIn(0, 65535)) }
                    lap.average_cadence?.roundToInt()?.let { setAvgCadence(it.coerceIn(0, 254).toShort()) }
                    lap.average_speed?.toFloat()?.let {
                        setAvgSpeed(it)
                        setEnhancedAvgSpeed(it)
                    }
                    lap.max_speed?.toFloat()?.let {
                        setMaxSpeed(it)
                        setEnhancedMaxSpeed(it)
                    }
                })
            }
            return
        }

        val elapsedSec = (activity.elapsed_time ?: activity.moving_time ?: 0).toFloat()
        val movingSec = (activity.moving_time ?: activity.elapsed_time ?: 0).toFloat()
        encoder.write(LapMesg().apply {
            setMessageIndex(0)
            setStartTime(DateTime(startInstant))
            setTimestamp(DateTime(endInstant))
            setEvent(Event.LAP)
            setEventType(EventType.STOP)
            setSport(sportType.fitSport)
            setSubSport(sportType.fitSubSport)
            setTotalElapsedTime(elapsedSec)
            setTotalTimerTime(movingSec)
            activity.distance?.toFloat()?.let { setTotalDistance(it) }
            activity.total_elevation_gain?.roundToInt()?.coerceAtLeast(0)?.let { setTotalAscent(it) }
            activity.average_heartrate?.roundToInt()?.let { setAvgHeartRate(it.coerceIn(0, 255).toShort()) }
            activity.max_heartrate?.roundToInt()?.let { setMaxHeartRate(it.coerceIn(0, 255).toShort()) }
            activity.average_watts?.roundToInt()?.let { setAvgPower(it.coerceIn(0, 65535)) }
            activity.average_cadence?.roundToInt()?.let { setAvgCadence(it.coerceIn(0, 254).toShort()) }
            activity.average_speed?.toFloat()?.let {
                setAvgSpeed(it)
                setEnhancedAvgSpeed(it)
            }
            activity.max_speed?.toFloat()?.let {
                setMaxSpeed(it)
                setEnhancedMaxSpeed(it)
            }
        })
    }

    private fun writeSession(
        encoder: FileEncoder,
        activity: StravaDetailedActivityDTO,
        sportType: StravaSportType,
        startInstant: Instant,
        endInstant: Instant,
        fallbackSeconds: Long,
    ) {
        val elapsedSec = (activity.elapsed_time ?: fallbackSeconds.toInt()).toFloat()
        val movingSec = (activity.moving_time ?: activity.elapsed_time ?: fallbackSeconds.toInt()).toFloat()

        encoder.write(SessionMesg().apply {
            setMessageIndex(0)
            setStartTime(DateTime(startInstant))
            setTimestamp(DateTime(endInstant))
            setEvent(Event.SESSION)
            setEventType(EventType.STOP)
            setTrigger(SessionTrigger.ACTIVITY_END)
            setSport(sportType.fitSport)
            setSubSport(sportType.fitSubSport)
            setTotalElapsedTime(elapsedSec)
            setTotalTimerTime(movingSec)
            activity.distance?.toFloat()?.let { setTotalDistance(it) }
            activity.calories?.roundToInt()?.coerceAtLeast(0)?.let { setTotalCalories(it) }
            activity.total_elevation_gain?.roundToInt()?.coerceAtLeast(0)?.let { setTotalAscent(it) }
            activity.average_heartrate?.roundToInt()?.let { setAvgHeartRate(it.coerceIn(0, 255).toShort()) }
            activity.max_heartrate?.roundToInt()?.let { setMaxHeartRate(it.coerceIn(0, 255).toShort()) }
            activity.average_watts?.roundToInt()?.let { setAvgPower(it.coerceIn(0, 65535)) }
            activity.max_watts?.let { setMaxPower(it.coerceIn(0, 65535)) }
            activity.weighted_average_watts?.let { setNormalizedPower(it.coerceIn(0, 65535)) }
            activity.average_cadence?.roundToInt()?.let { setAvgCadence(it.coerceIn(0, 254).toShort()) }
            activity.average_speed?.toFloat()?.let {
                setAvgSpeed(it)
                setEnhancedAvgSpeed(it)
            }
            activity.max_speed?.toFloat()?.let {
                setMaxSpeed(it)
                setEnhancedMaxSpeed(it)
            }
        })
    }
}
