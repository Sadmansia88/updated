package com.threadtrace.importer.application;

import com.threadtrace.importer.domain.ImportKind;
import com.threadtrace.importer.domain.RawRow;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Hands the parsed rows of a running import to the batch step (job parameters can only carry small values). */
@Component
public class PendingImports {
    public static final class Pending {
        final ImportKind kind;
        final List<RawRow> rows;
        final String actor;
        final AtomicInteger accepted = new AtomicInteger();
        final AtomicInteger rejected = new AtomicInteger();

        Pending(ImportKind kind, List<RawRow> rows, String actor) {
            this.kind = kind;
            this.rows = rows;
            this.actor = actor;
        }
    }

    private final Map<Long, Pending> byJob = new ConcurrentHashMap<>();

    Pending register(long jobId, ImportKind kind, List<RawRow> rows, String actor) {
        Pending p = new Pending(kind, rows, actor);
        byJob.put(jobId, p);
        return p;
    }

    Pending get(long jobId) {
        Pending p = byJob.get(jobId);
        if (p == null) {
            throw new IllegalStateException("No pending import " + jobId);
        }
        return p;
    }

    void remove(long jobId) {
        byJob.remove(jobId);
    }
}
