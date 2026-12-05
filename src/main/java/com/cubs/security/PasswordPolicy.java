package com.cubs.security;

import java.util.ArrayList;
import java.util.List;

public final class PasswordPolicy {

    private PasswordPolicy() {
    }

    public static List<String> validate(String password) {
        List<String> errors = new ArrayList<>();
        if (password == null || password.isEmpty()) {
            errors.add("Password is required.");
            return errors;
        }
        if (password.length() < 8) {
            errors.add("Password must contain at least 8 characters.");
        }
        if (password.chars().noneMatch(Character::isUpperCase)) {
            errors.add("Password must contain at least one uppercase letter.");
        }
        if (password.chars().noneMatch(Character::isLowerCase)) {
            errors.add("Password must contain at least one lowercase letter.");
        }
        if (password.chars().noneMatch(Character::isDigit)) {
            errors.add("Password must contain at least one digit.");
        }
        return errors;
    }

    public static boolean isValid(String password) {
        return validate(password).isEmpty();
    }
}
