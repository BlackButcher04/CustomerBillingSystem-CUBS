package com.cubs.core.error;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Resolves an {@link ErrorCode} to the wording the specification requires.
 *
 * <p>Falls back to the key itself rather than throwing: a missing translation must never turn a
 * validation message into a crash in front of the user.</p>
 */
@Component
public class Errors {

    private final MessageSource messages;

    public Errors(MessageSource messages) {
        this.messages = messages;
    }

    /** The specification's wording for a code, with placeholders substituted. */
    public String text(ErrorCode code, Object... args) {
        return text(code.messageKey(), args);
    }

    public String text(String key, Object... args) {
        try {
            return messages.getMessage(key, args, LocaleContextHolder.getLocale());
        } catch (RuntimeException missing) {
            return key;
        }
    }

    /**
     * The message to show for a failure, preferring a specific detail the service supplied
     * (for example the list of policy rules that were broken).
     */
    public String describe(CubsException failure) {
        String detail = failure.getMessage();
        String standard = text(failure.code());
        boolean detailIsSpecific = detail != null
                && !detail.isBlank()
                && !detail.equals(failure.code().name())
                && !detail.equals(failure.messageKey());
        return detailIsSpecific ? detail : standard;
    }
}
