package com.cubs.iam.auth;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The CUBS_07 password constraint: at least 8 characters, one uppercase, one lowercase, one digit.
 */
class PasswordPolicyTest {

    @Test
    @DisplayName("A compliant password has no problems")
    void acceptsCompliantPassword() {
        assertThat(PasswordPolicy.validate("Admin@123")).isEmpty();
        assertThat(PasswordPolicy.isValid("Abcdefg1")).isTrue();
    }

    @Test
    @DisplayName("Each broken rule is reported separately")
    void reportsEveryProblem() {
        List<String> problems = PasswordPolicy.validate("abc");

        assertThat(problems).hasSize(3);
        assertThat(problems).anyMatch(text -> text.contains("8 characters"));
        assertThat(problems).anyMatch(text -> text.contains("uppercase"));
        assertThat(problems).anyMatch(text -> text.contains("digit"));
    }

    @Test
    @DisplayName("Missing lowercase letter is caught")
    void requiresLowercase() {
        assertThat(PasswordPolicy.validate("ABCDEFG1"))
                .anyMatch(text -> text.contains("lowercase"));
    }

    @Test
    @DisplayName("Blank and null passwords are rejected, not ignored")
    void rejectsEmpty() {
        assertThat(PasswordPolicy.validate(null)).hasSize(1);
        assertThat(PasswordPolicy.validate("")).hasSize(1);
    }

    @Test
    @DisplayName("Eight characters is enough; seven is not")
    void boundaryIsEight() {
        assertThat(PasswordPolicy.isValid("Abcdefg1")).isTrue();
        assertThat(PasswordPolicy.isValid("Abcdef1")).isFalse();
    }

    @Test
    @DisplayName("Generated temporary passwords satisfy the policy")
    void temporaryPasswordsAreCompliant() {
        for (int i = 0; i < 200; i++) {
            String generated = TemporaryPasswords.generate();
            assertThat(PasswordPolicy.isValid(generated))
                    .as("generated '%s'", generated)
                    .isTrue();
        }
    }
}
