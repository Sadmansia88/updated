package com.threadtrace.passport.application;

import com.threadtrace.config.TtProperties;
import com.threadtrace.passport.domain.PassportPublished;
import com.threadtrace.passport.domain.PublicPassportView;
import com.threadtrace.shared.Json;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * QA4: the public passport keeps being served when the database is down. Every published public view is held in
 * memory and mirrored to disk, and loaded back at start-up. It only ever holds public views.
 */
@Component
public class PublicPassportCache {
    private static final Logger log = LoggerFactory.getLogger(PublicPassportCache.class);

    private final Path dir;
    private final Map<String, PublicPassportView> latest = new ConcurrentHashMap<>();
    private final Map<String, PublicPassportView> versions = new ConcurrentHashMap<>();

    public PublicPassportCache(TtProperties props) {
        this.dir = Path.of(props.cacheDir()).toAbsolutePath().normalize();
    }

    @PostConstruct
    void warmFromDisk() {
        if (!Files.isDirectory(dir)) {
            return;
        }
        try (Stream<Path> files = Files.list(dir)) {
            files.filter(f -> f.getFileName().toString().endsWith(".json")).forEach(f -> {
                try {
                    remember(Json.read(Files.readString(f), PublicPassportView.class));
                } catch (IOException | RuntimeException e) {
                    log.warn("Ignoring unreadable cache file {}", f, e);
                }
            });
        } catch (IOException e) {
            log.warn("Cannot read passport cache directory {}", dir, e);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void on(PassportPublished event) {
        put(event.publicView());
    }

    public void put(PublicPassportView view) {
        PublicPassportView existing = versions.get(versionKey(view.passportKey(), view.version()));
        remember(view);
        if (existing == null) {
            persist(view);
        }
    }

    public Optional<PublicPassportView> latest(String key) {
        return Optional.ofNullable(latest.get(key));
    }

    public Optional<PublicPassportView> version(String key, int version) {
        return Optional.ofNullable(versions.get(versionKey(key, version)));
    }

    /** The latest cached version of every passport, for the public website when the database is down. */
    public List<PublicPassportView> allLatest() {
        return latest.values().stream().sorted(Comparator.comparing(PublicPassportView::passportKey)).toList();
    }

    /** The cached version numbers of one passport, in order. */
    public List<Integer> versions(String key) {
        String prefix = key + "#";
        return versions.keySet().stream().filter(k -> k.startsWith(prefix))
                .map(k -> Integer.parseInt(k.substring(prefix.length()))).sorted().toList();
    }

    private void remember(PublicPassportView view) {
        versions.put(versionKey(view.passportKey(), view.version()), view);
        latest.merge(view.passportKey(), view, (a, b) -> a.version() >= b.version() ? a : b);
    }

    private void persist(PublicPassportView view) {
        try {
            Files.createDirectories(dir);
            Files.writeString(dir.resolve(view.passportKey() + ".v" + view.version() + ".json"), Json.write(view));
        } catch (IOException e) {
            log.warn("Cannot persist passport cache entry {}", view.passportKey(), e);
        }
    }

    private static String versionKey(String key, int version) {
        return key + "#" + version;
    }
}
