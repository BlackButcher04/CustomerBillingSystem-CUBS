package com.cubs.config;

import com.cubs.domain.security.AppUser;
import com.cubs.domain.security.Role;
import com.cubs.domain.security.UserStatus;
import com.cubs.repository.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the first administrator account on a fresh database. The password
 * is hashed at runtime, so no plain-text or pre-hashed credential lives in
 * the migration scripts.
 */
@Component
public class DataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private static final String DEFAULT_ADMIN_USERNAME = "admin";
    private static final String DEFAULT_ADMIN_PASSWORD = "Admin@123";

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(AppUserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() > 0) {
            return;
        }

        AppUser admin = new AppUser();
        admin.setUsername(DEFAULT_ADMIN_USERNAME);
        admin.setPasswordHash(passwordEncoder.encode(DEFAULT_ADMIN_PASSWORD));
        admin.setFullName("System Administrator");
        admin.setEmail("admin@cubs.local");
        admin.setContactNumber("0123456789");
        admin.setRole(Role.ADMIN);
        admin.setStatus(UserStatus.ACTIVE);
        admin.setMustChangePassword(true);
        users.save(admin);

        log.info("Seeded initial administrator '{}' (password change required at first sign-in).",
                DEFAULT_ADMIN_USERNAME);
    }
}
