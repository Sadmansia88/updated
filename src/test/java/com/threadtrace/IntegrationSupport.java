package com.threadtrace;

/** Shared constants so every integration-test class gets its own in-memory database and its own folders. */
public final class IntegrationSupport {
    public static final String H2_OPTIONS = ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1";
    public static final String URL = "spring.datasource.url=jdbc:h2:mem:";

    private IntegrationSupport() {
    }
}
