package com.cubs.core.security;

import java.util.EnumMap;
import java.util.Map;

/**
 * The authenticated principal and the rights resolved for it at sign-in.
 *
 * <p>CUBS_01 rule: "the rights that are loaded after a successful login are the rights that the
 * ADMIN assigned to the role of the user". CUBS_11 rule: "a change of the access control
 * applies at the next login of the affected user and does not interrupt the session that is
 * already active" — which is why this snapshot is taken once and never refreshed mid-session.</p>
 */
public record SignedInUser(
        Integer userId,
        String username,
        String fullName,
        String roleCode,
        Map<ModuleCode, AccessRight> rights) {

    public SignedInUser {
        rights = Map.copyOf(rights);
    }

    public static SignedInUser of(Integer userId, String username, String fullName, String roleCode,
                                  Map<ModuleCode, AccessRight> rights) {
        return new SignedInUser(userId, username, fullName, roleCode, new EnumMap<>(rights));
    }

    public boolean isAdmin() {
        return "ADMIN".equals(roleCode);
    }

    public AccessRight rightFor(ModuleCode module) {
        return rights.getOrDefault(module, AccessRight.NONE);
    }

    public String initials() {
        if (fullName == null || fullName.isBlank()) {
            return username == null ? "?" : username.substring(0, 1).toUpperCase();
        }
        String[] parts = fullName.trim().split("\\s+");
        StringBuilder initials = new StringBuilder();
        for (int i = 0; i < Math.min(2, parts.length); i++) {
            if (!parts[i].isEmpty()) {
                initials.append(Character.toUpperCase(parts[i].charAt(0)));
            }
        }
        return initials.toString();
    }
}
