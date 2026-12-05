package com.cubs.iam.domain;

/** Account status. A user is never deleted while documents or audit rows refer to it (CUBS_07 rule). */
public enum UserStatus {

    ACTIVE("Active"),
    INACTIVE("Inactive");

    private final String label;

    UserStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
