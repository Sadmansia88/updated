package com.threadtrace.evidence.infra.storage;

import com.threadtrace.config.TtProperties;
import com.threadtrace.evidence.application.EvidenceStorage;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Component
public class LocalDiskEvidenceStorage implements EvidenceStorage {
    private final Path base;

    public LocalDiskEvidenceStorage(TtProperties props) {
        this.base = Path.of(props.evidenceDir()).toAbsolutePath().normalize();
    }

    @Override
    public String store(String originalName, InputStream content) throws IOException {
        Files.createDirectories(base);
        String safe = originalName == null ? "file" : originalName.replaceAll("[^A-Za-z0-9._-]", "_");
        String key = UUID.randomUUID() + "-" + safe;
        Files.copy(content, resolve(key), StandardCopyOption.REPLACE_EXISTING);
        return key;
    }

    @Override
    public InputStream open(String key) throws IOException {
        return Files.newInputStream(resolve(key));
    }

    private Path resolve(String key) {
        Path p = base.resolve(key).normalize();
        if (!p.startsWith(base)) {
            throw new IllegalArgumentException("Illegal storage key");
        }
        return p;
    }
}
