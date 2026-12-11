package com.threadtrace.importer.application;

import com.threadtrace.importer.application.PendingImports.Pending;
import com.threadtrace.importer.domain.RawRow;
import com.threadtrace.importer.infra.jdbc.ImportRepository;
import com.threadtrace.lot.application.LotEventService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Imports one row in its own transaction: a rejected row rolls back only itself, never the rows around it,
 * and every accepted row goes through exactly the same rules as an event posted to the API (mass balance included).
 */
@Component
public class RowImporter {
    private final RowTranslator translator;
    private final LotEventService events;
    private final ImportRepository repo;
    private final TransactionTemplate perRow;

    public RowImporter(RowTranslator translator, LotEventService events, ImportRepository repo,
                       PlatformTransactionManager tm) {
        this.translator = translator;
        this.events = events;
        this.repo = repo;
        this.perRow = new TransactionTemplate(tm);
        this.perRow.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    void importRow(long jobId, Pending pending, RawRow row) {
        try {
            perRow.executeWithoutResult(status -> events.record(translator.translate(pending.kind, row), pending.actor));
            pending.accepted.incrementAndGet();
        } catch (RuntimeException e) {
            pending.rejected.incrementAndGet();
            repo.insertReject(jobId, row.rowNo(), RowTranslator.reasonOf(e), row.raw());
        }
    }
}
