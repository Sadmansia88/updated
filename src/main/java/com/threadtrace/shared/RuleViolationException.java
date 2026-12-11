package com.threadtrace.shared;

/** A business rule refused the request (mass balance, lot state, cross-brand mix, ...). */
public class RuleViolationException extends RuntimeException {
    private final String code;

    public RuleViolationException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
