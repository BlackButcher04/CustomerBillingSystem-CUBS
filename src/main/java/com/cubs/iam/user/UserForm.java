package com.cubs.iam.user;

import com.cubs.iam.domain.Role;

/**
 * What the user form submits (CUBS_07 step 2: name, username, e-mail, contact number, role,
 * password).
 *
 * @param password only used when creating; ignored when updating
 */
public record UserForm(
        String fullName,
        String username,
        String email,
        String contactNumber,
        Role role,
        String password) {

    public UserForm trimmed() {
        return new UserForm(
                trim(fullName),
                trim(username),
                trim(email),
                trim(contactNumber),
                role,
                password);
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }
}
