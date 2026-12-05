package com.cubs.security;

import com.cubs.domain.security.AccessRight;
import com.cubs.domain.security.AppUser;
import com.cubs.domain.security.ModuleCode;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;

/**
 * Holds the authenticated user and the effective rights loaded at sign-in.
 * The desktop application is single-session, so a singleton is sufficient.
 */
@Component
public class SessionContext {

    private AppUser user;
    private Map<ModuleCode, EnumSet<AccessRight>> permissions = Map.of();

    public void start(AppUser user, Map<ModuleCode, EnumSet<AccessRight>> permissions) {
        this.user = user;
        Map<ModuleCode, EnumSet<AccessRight>> copy = new EnumMap<>(ModuleCode.class);
        permissions.forEach((module, rights) -> copy.put(module, EnumSet.copyOf(rights)));
        this.permissions = Map.copyOf(copy);
    }

    public void clear() {
        user = null;
        permissions = Map.of();
    }

    public AppUser getUser() {
        return user;
    }

    public boolean isAuthenticated() {
        return user != null;
    }

    public boolean isAdmin() {
        return user != null && user.getRole() == com.cubs.domain.security.Role.ADMIN;
    }

    public boolean has(ModuleCode module, AccessRight right) {
        EnumSet<AccessRight> rights = permissions.get(module);
        return rights != null && rights.contains(right);
    }

    public boolean hasView(ModuleCode module) {
        return has(module, AccessRight.VIEW);
    }

    public boolean hasAdd(ModuleCode module) {
        return has(module, AccessRight.ADD);
    }

    public boolean hasEdit(ModuleCode module) {
        return has(module, AccessRight.EDIT);
    }

    public boolean hasDelete(ModuleCode module) {
        return has(module, AccessRight.DELETE);
    }
}
