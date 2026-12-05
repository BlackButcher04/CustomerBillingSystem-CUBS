package com.cubs.iam.auth;

import com.cubs.iam.domain.AppUser;
import com.cubs.iam.domain.Role;
import com.cubs.iam.domain.UserStatus;
import com.cubs.iam.repository.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Creates the first administrator so that a fresh database can be signed into.
 *
 * <p>The account is flagged {@code must_change_password}, so the published default password
 * cannot survive first use.</p>
 */
@Component
public class FirstRunInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FirstRunInitializer.class);

    static final String DEFAULT_USERNAME = "admin";
    static final String DEFAULT_PASSWORD = "Admin@123";

    private final AppUserRepository users;
    private final PasswordHasher hasher;
    private final Clock clock;

    public FirstRunInitializer(AppUserRepository users, PasswordHasher hasher, Clock clock) {
        this.users = users;
        this.hasher = hasher;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() > 0) {
            return;
        }

        AppUser admin = new AppUser();
        admin.setUsername(DEFAULT_USERNAME);
        admin.setFullName("System Administrator");
        admin.setEmail("admin@cubs.local");
        admin.setRole(Role.ADMIN);
        admin.setStatus(UserStatus.ACTIVE);
        admin.setPasswordHash(hasher.hash(DEFAULT_PASSWORD));
        admin.setMustChangePassword(true);
        admin.setCreatedAt(LocalDateTime.now(clock));
        users.save(admin);

        log.warn("No accounts existed. Created the first administrator '{}' with the temporary "
                + "password '{}'. It must be changed at first sign-in.", DEFAULT_USERNAME, DEFAULT_PASSWORD);
    }
}
