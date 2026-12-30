package org.freekode.tp2intervals.integration.platform.trainerroad.member

import org.springframework.cache.annotation.CacheConfig
import org.springframework.cache.annotation.Cacheable
import org.springframework.stereotype.Repository

@CacheConfig(cacheNames = ["trUsernameCache"])
@Repository
class TRUsernameRepository(
    private val trainerRoadMemberApiClient: TrainerRoadMemberApiClient,
) {
    @Cacheable(keyGenerator = "trainerRoadCacheKeyGenerator")
    fun getUsername(): String {
        return trainerRoadMemberApiClient.getMember().Username!!
    }

    @Cacheable(cacheNames = ["trMemberIdCache"], keyGenerator = "trainerRoadCacheKeyGenerator")
    fun getMemberId(): Long {
        return trainerRoadMemberApiClient.getMember().MemberId
    }
}
