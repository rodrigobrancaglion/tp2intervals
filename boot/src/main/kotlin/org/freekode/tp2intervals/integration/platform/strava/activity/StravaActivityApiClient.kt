package org.freekode.tp2intervals.integration.platform.strava.activity

import org.freekode.tp2intervals.integration.platform.strava.activity.dto.StravaActivityResponseDTO
import org.freekode.tp2intervals.integration.platform.strava.activity.dto.StravaDetailedActivityDTO
import org.freekode.tp2intervals.integration.platform.strava.activity.dto.StravaStreamDTO
import org.springframework.cloud.openfeign.FeignClient
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestParam

/**
 * Feign client for reading Strava athlete activities, detailed metadata, and activity streams.
 */
@FeignClient(
    value = "StravaActivityApiClient",
    url = "\${app.strava.api-url}/api/v3",
    dismiss404 = true,
    primary = false,
    configuration = [StravaActivityClientConfig::class]
)
interface StravaActivityApiClient {

    @GetMapping("/athlete/activities")
    fun getAthleteActivities(
        @RequestParam("after") after: Long,
        @RequestParam("before") before: Long,
        @RequestParam("page") page: Int,
        @RequestParam("per_page") perPage: Int = 200,
    ): List<StravaActivityResponseDTO>

    @GetMapping("/activities/{id}")
    fun getActivityById(@PathVariable("id") id: Long): StravaDetailedActivityDTO?

    @GetMapping("/activities/{id}/streams")
    fun getActivityStreams(
        @PathVariable("id") id: Long,
        @RequestParam("keys") keys: String = "time,latlng,distance,altitude,velocity_smooth,heartrate,cadence,watts,temp",
        @RequestParam("key_by_type") keyByType: Boolean = true,
    ): Map<String, StravaStreamDTO>?
}
