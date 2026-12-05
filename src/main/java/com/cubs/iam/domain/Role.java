package com.cubs.iam.domain;

/** The two roles the specification recognises (CUBS_01 step 6, CUBS_07 step 2). */
public enum Role {

    USER("User"),
    ADMIN("Administrator");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public boolean isAdmin() {
        return this == ADMIN;
    }
}
