package com.cubs.iam.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * The account lockout rule shown on the sign-in screen: after five failed attempts the account
 * locks for fifteen minutes.
 *
 * <p>The use case spec only requires that the account be "active and not locked" (CUBS_01
 * pre-condition); the numbers come from the approved design. They are configuration, not
 * constants, so they can be changed without a rebuild.</p>
 */
@Component
public class LockoutPolicy {

    private final int maxFailedAttempts;
    private final Duration lockDuration;

    public LockoutPolicy(
            @Value("${cubs.security.max-failed-attempts:5}") int maxFailedAttempts,
            @Value("${cubs.security.lock-minutes:15}") int lockMinutes) {
        if (maxFailedAttempts < 1) {
            throw new IllegalArgumentException("max-failed-attempts must be at least 1");
        }
        this.maxFailedAttempts = maxFailedAttempts;
        this.lockDuration = Duration.ofMinutes(Math.max(1, lockMinutes));
    }

    public int maxFailedAttempts() {
        return maxFailedAttempts;
    }

    public Duration lockDuration() {
        return lockDuration;
    }
}
