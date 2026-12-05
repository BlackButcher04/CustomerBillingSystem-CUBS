package com.cubs.iam.auth;

import com.cubs.iam.domain.AppUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Delivers credentials by e-mail when a mail server is configured, and records them otherwise.
 *
 * <p>CUBS_01 A-1 and CUBS_07 A-2 both require the system to send the temporary password "to the
 * registered e-mail address of the user". That needs an SMTP account, which this project does not
 * have, so the behaviour is decided at runtime rather than by a code change:</p>
 *
 * <ul>
 *   <li>with {@code spring.mail.host} set, a {@link JavaMailSender} exists and the message is
 *       actually sent;</li>
 *   <li>without it, the message is written to the log at WARN, so the gap is visible during
 *       acceptance testing instead of looking like a working feature.</li>
 * </ul>
 *
 * <p>Either way the administrator is shown the temporary password on screen, so a deployment
 * without mail can still hand it over.</p>
 */
@Component
public class MailCredentialDelivery implements CredentialDelivery {

    private static final Logger log = LoggerFactory.getLogger(MailCredentialDelivery.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String fromAddress;
    private final String applicationName;

    public MailCredentialDelivery(ObjectProvider<JavaMailSender> mailSender,
                                  @Value("${cubs.mail.from:no-reply@cubs.local}") String fromAddress,
                                  @Value("${spring.application.name:CUBS}") String applicationName) {
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
        this.applicationName = applicationName;
    }

    @Override
    public void sendNewAccount(AppUser user, String password) {
        send(user, "Your " + applicationName + " account",
                "An account has been created for you.\n\n"
                        + "Username: " + user.getUsername() + "\n"
                        + "Password: " + password + "\n\n"
                        + "You must choose a new password the first time you sign in.");
    }

    @Override
    public void sendTemporaryPassword(AppUser user, String temporaryPassword) {
        send(user, "Your " + applicationName + " temporary password",
                "Your password has been reset by the administrator.\n\n"
                        + "Username: " + user.getUsername() + "\n"
                        + "Temporary password: " + temporaryPassword + "\n\n"
                        + "You must choose a new password the next time you sign in.");
    }

    /** @return true when the message was actually sent */
    private boolean send(AppUser user, String subject, String body) {
        JavaMailSender sender = mailSender.getIfAvailable();

        if (sender == null) {
            log.warn("EMAIL NOT CONFIGURED - nothing was sent to {}. Message follows.\n"
                            + "Subject: {}\n{}",
                    user.getEmail(), subject, body);
            return false;
        }
        if (user.getEmail() == null || user.getEmail().isBlank()) {
            log.warn("No e-mail address on account '{}'; the message was not sent.", user.getUsername());
            return false;
        }

        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(user.getEmail());
            message.setSubject(subject);
            message.setText(body);
            sender.send(message);
            return true;
        } catch (RuntimeException failure) {
            // A mail outage must not fail the account operation that triggered it.
            log.error("Could not send mail to {}: {}", user.getEmail(), failure.getMessage());
            return false;
        }
    }
}
