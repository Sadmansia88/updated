package com.threadtrace;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.util.FileSystemUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

/** Shared constants so every integration-test class gets its own in-memory database and its own folders. */
public final class IntegrationSupport {
    public static final String H2_OPTIONS = ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1";
    public static final String URL = "spring.datasource.url=jdbc:h2:mem:";

    private IntegrationSupport() {
    }

    /**
     * Points the evidence and passport-cache folders at {@code target/test-data/<name>}, emptied first. The database
     * is in memory and starts empty on every run, so files left by an earlier run (cached passport versions above
     * all) must not be loaded back into the new one.
     */
    public static void freshDirs(DynamicPropertyRegistry registry, String name) {
        Path base = Path.of("target", "test-data", name).toAbsolutePath();
        try {
            FileSystemUtils.deleteRecursively(base);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        registry.add("threadtrace.evidence-dir", () -> base.resolve("evidence").toString());
        registry.add("threadtrace.cache-dir", () -> base.resolve("cache").toString());
    }
}
