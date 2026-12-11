package com.threadtrace.shared;

/** Also used when a resource exists but the caller may not see it, so existence is never leaked. */
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) {
        super(message);
    }
}
