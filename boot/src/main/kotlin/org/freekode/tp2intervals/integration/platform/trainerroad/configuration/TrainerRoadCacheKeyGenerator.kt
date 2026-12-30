package org.freekode.tp2intervals.integration.platform.trainerroad.configuration

import org.freekode.tp2intervals.config.UserKeyGenerator
import org.freekode.tp2intervals.utils.UserContextHolder
import org.springframework.cache.interceptor.KeyGenerator
import org.springframework.stereotype.Component
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

@Component("trainerRoadCacheKeyGenerator")
class TrainerRoadCacheKeyGenerator(
    private val userKeyGenerator: UserKeyGenerator,
) : KeyGenerator {
    private val versions = ConcurrentHashMap<String, Long>()

    override fun generate(target: Any, method: Method, vararg params: Any?): Any {
        val username = UserContextHolder.username
        val version = versions[username] ?: 0L
        return "${username.length}:$username:$version:${userKeyGenerator.generate(target, method, *params)}"
    }

    fun invalidateCurrentUser() {
        // Old entries expire under the existing cache TTL; the new version makes them unreachable.
        versions.merge(UserContextHolder.username, 1L, Long::plus)
    }
}
