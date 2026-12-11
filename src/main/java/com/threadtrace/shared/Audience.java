package com.threadtrace.shared;

/** Who is looking. Ordered from least to most privileged. */
public enum Audience {
    PUBLIC, BRAND, AUDITOR;

    /** True when this audience may see a field that needs at least {@code minimum}. */
    public boolean atLeast(Audience minimum) {
        return this.ordinal() >= minimum.ordinal();
    }
}
