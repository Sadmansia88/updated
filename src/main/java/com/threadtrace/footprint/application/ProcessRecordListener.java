package com.threadtrace.footprint.application;

import com.threadtrace.footprint.domain.AllocationStrategy;
import com.threadtrace.footprint.infra.jdbc.ProcessRecordRepository;
import com.threadtrace.lot.domain.ProcessDataCaptured;
import com.threadtrace.lot.domain.ProcessDataCaptured.OutputShare;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Observer: apportions the measured water, energy and material of one event over its output lots (FR6). */
@Component
public class ProcessRecordListener {
    private final ProcessRecordRepository repo;
    private final AllocationStrategies strategies;

    public ProcessRecordListener(ProcessRecordRepository repo, AllocationStrategies strategies) {
        this.repo = repo;
        this.strategies = strategies;
    }

    @EventListener
    public void on(ProcessDataCaptured e) {
        AllocationStrategy strategy = strategies.current();
        double total = 0;
        for (OutputShare s : e.outputs()) {
            total += strategy.weight(s.massKg(), s.pieces());
        }
        if (total <= 0) {
            return;
        }
        for (OutputShare s : e.outputs()) {
            double share = strategy.weight(s.massKg(), s.pieces()) / total;
            repo.insert(s.lotId(), nz(e.waterLitres()) * share, nz(e.energyKwh()) * share, e.energyFactor(),
                    nz(e.materialKg()) * share, e.materialFactor());
        }
    }

    private static double nz(Double v) {
        return v == null ? 0 : v;
    }
}
