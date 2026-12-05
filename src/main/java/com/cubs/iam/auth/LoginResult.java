package com.cubs.iam.auth;

import com.cubs.core.security.SignedInUser;

/**
 * Outcome of a successful sign-in.
 *
 * @param user               the principal and the rights resolved for this session
 * @param mustChangePassword true when the account holds a temporary password, in which case the
 *                           caller must show the change-password screen before the dashboard
 */
public record LoginResult(SignedInUser user, boolean mustChangePassword) {
}
