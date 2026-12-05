package com.cubs.core.security;

import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Holds the signed-in user for this desktop process.
 *
 * <p>A desktop application has exactly one session, so this is a single-slot holder rather than
 * a thread-local. It is written by the authentication service and read by the UI and by the
 * services that enforce permissions. {@link #clear()} must run on sign-out so the next user of
 * the same window cannot inherit the previous one's rights.</p>
 */
@Component
public class SessionContext {

    private SignedInUser current;

    public void signIn(SignedInUser user) {
        this.current = user;
    }

    public void clear() {
        this.current = null;
    }

    public boolean isAuthenticated() {
        return current != null;
    }

    public Optional<SignedInUser> current() {
        return Optional.ofNullable(current);
    }

    /** Throws rather than returning a default: every caller is a screen that requires a session. */
    public SignedInUser require() {
        if (current == null) {
            throw new IllegalStateException("No user is signed in.");
        }
        return current;
    }

    public boolean isAdmin() {
        return current != null && current.isAdmin();
    }

    public boolean canView(ModuleCode module) {
        return current != null && current.rightFor(module).canView();
    }

    public boolean canAdd(ModuleCode module) {
        return current != null && current.rightFor(module).canAdd();
    }

    public boolean canEdit(ModuleCode module) {
        return current != null && current.rightFor(module).canEdit();
    }

    public boolean canDelete(ModuleCode module) {
        return current != null && current.rightFor(module).canDelete();
    }
}
