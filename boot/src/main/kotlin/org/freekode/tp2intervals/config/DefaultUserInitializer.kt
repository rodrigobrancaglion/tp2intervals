package org.freekode.tp2intervals.config

import jakarta.annotation.PostConstruct
import org.freekode.tp2intervals.config.log.AppLogger
import org.freekode.tp2intervals.model.user.UserEntity
import org.freekode.tp2intervals.model.user.UserRepository
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component

@Component
class DefaultUserInitializer(
    private val userRepository: UserRepository,
    private val passwordEncoder: PasswordEncoder
) {
     private val logger = AppLogger.get(this.javaClass)

    @PostConstruct
    fun init() {
        val existingAdmin = userRepository.findByUsername("admin")
        if (existingAdmin == null) {
            logger.infoL3In("Default user 'admin' not found. Creating it.")
            val admin = UserEntity(
                username = "admin",
                passwordHash = passwordEncoder.encode("admin"),
                email = "admin@tp2intervals.local"
            )
            userRepository.save(admin)
        } else if (existingAdmin.passwordHash == DEFAULT_ADMIN_PASSWORD_PLACEHOLDER) {
            // The original Liquibase seed uses a placeholder BCrypt string that cannot
            // authenticate. Replace only that untouched default so changed passwords stay intact.
            logger.infoL3In("Replacing the invalid default admin password hash.")
            existingAdmin.passwordHash = passwordEncoder.encode("admin")
            userRepository.save(existingAdmin)
        }
    }

    private companion object {
        const val DEFAULT_ADMIN_PASSWORD_PLACEHOLDER =
            "\$2a\$10\$0z1b44GgB43s7W173T6w/ux2wM/8Fh1gY180z.tA01234567890ab"
    }
}
