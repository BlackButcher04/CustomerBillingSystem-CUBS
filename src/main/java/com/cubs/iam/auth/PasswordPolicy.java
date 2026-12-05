package com.cubs.iam.auth;

import java.util.ArrayList;
import java.util.List;

/**
 * The password rule from CUBS_07 constraint: "at least eight (8) characters, including one
 * uppercase letter, one lowercase letter and one digit."
 *
 * <p>Returns every problem rather than the first, so the form can list them together instead of
 * making the user fix them one at a time.</p>
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;

    private PasswordPolicy() {
    }

    public static List<String> validate(String password) {
        List<String> problems = new ArrayList<>();

        if (password == null || password.isEmpty()) {
            problems.add("A password is required.");
            return problems;
        }
        if (password.length() < MIN_LENGTH) {
            problems.add("Use at least " + MIN_LENGTH + " characters.");
        }
        if (password.chars().noneMatch(Character::isUpperCase)) {
            problems.add("Include at least one uppercase letter.");
        }
        if (password.chars().noneMatch(Character::isLowerCase)) {
            problems.add("Include at least one lowercase letter.");
        }
        if (password.chars().noneMatch(Character::isDigit)) {
            problems.add("Include at least one digit.");
        }
        return problems;
    }

    public static boolean isValid(String password) {
        return validate(password).isEmpty();
    }
}
