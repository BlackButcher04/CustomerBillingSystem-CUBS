package com.cubs.core.security;

/**
 * The four rights the specification grants per module (CUBS_11 constraint).
 *
 * <p>Immutable value object living in {@code core.security} so both the persistence entities
 * and the session can use it without depending on each other.</p>
 *
 * <p>{@link #intersect(AccessRight)} exists because of the CUBS_11 rule "the access control of
 * a user may not be higher than the access control of the role to which the user belongs": a
 * per-user override can only ever narrow the role, never widen it.</p>
 */
public record AccessRight(boolean canView, boolean canAdd, boolean canEdit, boolean canDelete) {

    public static final AccessRight NONE = new AccessRight(false, false, false, false);
    public static final AccessRight VIEW = new AccessRight(true, false, false, false);
    public static final AccessRight ALL = new AccessRight(true, true, true, true);

    /** CUBS_11 E-1: a module left with no right at all is invalid. */
    public boolean hasAny() {
        return canView || canAdd || canEdit || canDelete;
    }

    public AccessRight intersect(AccessRight other) {
        return new AccessRight(
                canView && other.canView,
                canAdd && other.canAdd,
                canEdit && other.canEdit,
                canDelete && other.canDelete);
    }

    public static AccessRight of(boolean canView, boolean canAdd, boolean canEdit, boolean canDelete) {
        return new AccessRight(canView, canAdd, canEdit, canDelete);
    }
}
