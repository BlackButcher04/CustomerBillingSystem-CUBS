package com.cubs.core.error;

/**
 * A failure that the user is meant to see, carrying the spec-defined message code.
 *
 * <p>Unchecked by design: services throw it from inside a transaction so the whole unit of
 * work rolls back, and the UI layer is the single place that turns it into an inline alert
 * or a dialog.</p>
 */
public class CubsException extends RuntimeException {

    private final ErrorCode code;

    public CubsException(ErrorCode code, String detail) {
        super(detail == null ? code.name() : detail);
        this.code = code;
    }

    public CubsException(ErrorCode code) {
        this(code, null);
    }

    public ErrorCode code() {
        return code;
    }

    public String messageKey() {
        return code.messageKey();
    }
}
