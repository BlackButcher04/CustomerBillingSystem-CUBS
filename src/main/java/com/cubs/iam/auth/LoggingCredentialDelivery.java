package com.cubs.iam.auth;

import com.cubs.iam.domain.AppUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Default {@link CredentialDelivery}: records the message instead of sending it.
 *
 * <p>Deliberately loud in the log rather than silent, so that a missing mail configuration is
 * visible during acceptance testing instead of looking like a working feature.</p>
 */
@Component
public class LoggingCredentialDelivery implements CredentialDelivery {

    private static final Logger log = LoggerFactory.getLogger(LoggingCredentialDelivery.class);

    @Override
    public void sendNewAccount(AppUser user, String password) {
        log.warn("EMAIL NOT CONFIGURED - credentials for '{}' ({}) were not sent. "
                        + "Temporary password: {}",
                user.getUsername(), user.getEmail(), password);
    }

    @Override
    public void sendTemporaryPassword(AppUser user, String temporaryPassword) {
        log.warn("EMAIL NOT CONFIGURED - temporary password for '{}' ({}) was not sent. "
                        + "Temporary password: {}",
                user.getUsername(), user.getEmail(), temporaryPassword);
    }
}
