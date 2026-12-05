package com.cubs.iam.auth;

import com.cubs.iam.domain.AppUser;

/**
 * Hands credentials to the account holder.
 *
 * <p>The specification says the system "sends that temporary password to the registered e-mail
 * address of the user" (CUBS_01 A-1, CUBS_07 A-2). No SMTP account has been supplied for this
 * project, so the shipped implementation writes the message to the application log and the
 * administrator is shown the temporary password on screen to pass on.</p>
 *
 * <p>This interface exists so that adding real mail later is one class, not a change to the
 * user service.</p>
 */
public interface CredentialDelivery {

    /** A brand-new account, with the password chosen by the administrator. */
    void sendNewAccount(AppUser user, String password);

    /** A reset: the generated temporary password that must be changed at next sign-in. */
    void sendTemporaryPassword(AppUser user, String temporaryPassword);
}
