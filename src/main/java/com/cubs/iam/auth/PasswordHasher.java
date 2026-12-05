package com.cubs.iam.auth;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * BCrypt hashing for account passwords.
 *
 * <p>CUBS_01 rule: "every user password shall be stored in the database by using a strong
 * cryptographic hashing algorithm." CUBS_07 says the same for user management. BCrypt with a
 * work factor of 12 is deliberately slow (~200 ms), which is the property that makes an offline
 * guess expensive; sign-in is infrequent enough that the cost is invisible.</p>
 *
 * <p>{@code password_hash} is {@code VARCHAR(100)} and a BCrypt hash is 60 characters, so it
 * fits with room for a future algorithm change.</p>
 */
@Component
public class PasswordHasher {

    private static final int WORK_FACTOR = 12;

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(WORK_FACTOR);

    public String hash(String rawPassword) {
        return encoder.encode(rawPassword);
    }

    public boolean matches(String rawPassword, String storedHash) {
        if (rawPassword == null || storedHash == null || storedHash.isBlank()) {
            return false;
        }
        return encoder.matches(rawPassword, storedHash);
    }
}
