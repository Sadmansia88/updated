package com.threadtrace.evidence.application;

import java.io.IOException;
import java.io.InputStream;

/** Port: where evidence files live. Local disk today; a MinIO/S3 adapter can replace it without touching callers. */
public interface EvidenceStorage {
    /** Stores the content and returns the storage key. */
    String store(String originalName, InputStream content) throws IOException;

    InputStream open(String key) throws IOException;
}
