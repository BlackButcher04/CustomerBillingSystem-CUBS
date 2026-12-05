package com.cubs.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordPolicyTest {

    @Test
    void acceptsPasswordThatMeetsEveryRule() {
        assertThat(PasswordPolicy.validate("Admin@123")).isEmpty();
        assertThat(PasswordPolicy.isValid("GoodPass9")).isTrue();
    }

    @Test
    void reportsEveryMissingRule() {
        assertThat(PasswordPolicy.validate("short")).contains(
                "Password must contain at least 8 characters.",
                "Password must contain at least one uppercase letter.",
                "Password must contain at least one digit.");

        assertThat(PasswordPolicy.validate("ALLUPPER1")).contains(
                "Password must contain at least one lowercase letter.");
    }

    @Test
    void rejectsEmptyPassword() {
        assertThat(PasswordPolicy.validate("")).containsExactly("Password is required.");
        assertThat(PasswordPolicy.validate(null)).containsExactly("Password is required.");
    }
}
