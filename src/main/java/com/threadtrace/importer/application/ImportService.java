package com.threadtrace.importer.application;

import com.threadtrace.importer.application.PendingImports.Pending;
import com.threadtrace.importer.domain.ImportKind;
import com.threadtrace.importer.domain.RawRow;
import com.threadtrace.importer.domain.RowSource;
import com.threadtrace.importer.infra.jdbc.ImportRepository;
import com.threadtrace.shared.NotFoundException;
import com.threadtrace.shared.RuleViolationException;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.util.List;

/** FR9: parses a factory export through the matching adapter, runs the batch job, and reports rejected rows. */
@Service
public class ImportService {

    public record Report(long jobId, String kind, String fileName, int totalRows, int accepted, int rejected,
                         String status, List<ImportRepository.Reject> rejects) {
    }

    private final List<RowSource> sources;
    private final RowTranslator translator;
    private final PendingImports pending;
    private final ImportRepository repo;
    private final JobLauncher launcher;
    private final Job importJob;
    private final Clock clock;

    public ImportService(List<RowSource> sources, RowTranslator translator, PendingImports pending,
                         ImportRepository repo, JobLauncher launcher, Job importJob, Clock clock) {
        this.sources = sources;
        this.translator = translator;
        this.pending = pending;
        this.repo = repo;
        this.launcher = launcher;
        this.importJob = importJob;
        this.clock = clock;
    }

    public Report run(ImportKind kind, String fileName, InputStream in, String actor) {
        RowSource source = sources.stream().filter(s -> s.supports(fileName)).findFirst()
                .orElseThrow(() -> new RuleViolationException("UNSUPPORTED_FORMAT",
                        "Only .csv and .xlsx files can be imported, got " + fileName));
        List<RawRow> rows;
        try {
            rows = source.read(in);
        } catch (IOException | RuntimeException e) {
            throw new RuleViolationException("UNREADABLE_FILE", "Cannot read " + fileName + ": " + e.getMessage());
        }
        if (!rows.isEmpty()) {
            List<String> missing = translator.missingColumns(kind, rows.get(0));
            if (!missing.isEmpty()) {
                throw new RuleViolationException("MISSING_COLUMNS", kind + " needs the columns " + missing);
            }
        }
        long jobId = repo.insertJob(kind.name(), fileName, rows.size(), clock.millis());
        Pending p = pending.register(jobId, kind, rows, actor);
        String status;
        try {
            JobParameters params = new JobParametersBuilder().addLong("importJobId", jobId).toJobParameters();
            JobExecution exec = launcher.run(importJob, params);
            status = exec.getStatus() == BatchStatus.COMPLETED ? "COMPLETED" : "FAILED";
        } catch (Exception e) {
            status = "FAILED";
        } finally {
            pending.remove(jobId);
        }
        repo.finishJob(jobId, p.accepted.get(), p.rejected.get(), status);
        return report(jobId);
    }

    public Report report(long jobId) {
        ImportRepository.Job j = repo.job(jobId).orElseThrow(() -> new NotFoundException("Unknown import " + jobId));
        return new Report(j.id(), j.kind(), j.fileName(), j.totalRows(), j.accepted(), j.rejected(), j.status(),
                repo.rejects(jobId));
    }
}
