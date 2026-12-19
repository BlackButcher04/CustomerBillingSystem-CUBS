package com.cubs.iam.audit;

/**
 * The actions the system records, as written into {@code audit_trail.action_type}.
 *
 * <p>Kept as a name-plus-code enum rather than storing the enum directly, because the column is
 * free text and must be able to display rows written by an older build.</p>
 */
public enum AuditAction {

    LOGIN("Signed in"),
    LOGIN_FAILED("Sign-in failed"),
    LOGOUT("Signed out"),
    PASSWORD_CHANGED("Password changed"),
    PASSWORD_RESET("Password reset by administrator"),

    USER_CREATED("User created"),
    USER_UPDATED("User updated"),
    USER_DEACTIVATED("User deactivated"),

    ACCESS_CONTROL_CHANGED("Access control changed"),
    ACCESS_CONTROL_RESET("Access control reset to role defaults"),

    // Reserved for later milestones so the vocabulary is fixed in one place.
    DOCUMENT_CREATED("Document created"),
    DOCUMENT_UPDATED("Document updated"),
    DOCUMENT_DELETED("Document deleted"),
    DOCUMENT_ARCHIVED("Document archived"),
    TEMPLATE_SAVED("Report template saved"),
    TEMPLATE_REMOVED("Report template removed");

    private final String label;

    AuditAction(String label) {
        this.label = label;
    }

    /** Stored in the database. */
    public String code() {
        return name();
    }

    public String label() {
        return label;
    }
}
