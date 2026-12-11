package com.threadtrace.footprint.application;

import com.threadtrace.config.TtProperties;
import com.threadtrace.footprint.domain.Footprint;
import com.threadtrace.footprint.infra.jdbc.ProcessRecordRepository;
import com.threadtrace.lot.application.LineageBuilder;
import com.threadtrace.lot.domain.LineageComponent;
import com.threadtrace.lot.domain.Lot;
import com.threadtrace.lot.application.TraceService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR6: water, energy and CO2e of a lot, rolled up through its whole lineage. */
@Service
@Transactional(readOnly = true)
public class FootprintService {
    private final LineageBuilder builder;
    private final ProcessRecordRepository records;
    private final TtProperties props;
    private final AllocationStrategies strategies;

    public FootprintService(LineageBuilder builder, ProcessRecordRepository records, TtProperties props,
                            AllocationStrategies strategies) {
        this.builder = builder;
        this.records = records;
        this.props = props;
        this.strategies = strategies;
    }

    public FootprintVisitor newVisitor() {
        return new FootprintVisitor(records, props, strategies.current());
    }

    public Footprint ofLot(Lot lot) {
        LineageComponent lineage = builder.buildBackward(lot, TraceService.MAX_DEPTH);
        return lineage.accept(newVisitor());
    }

    /** Footprint of one piece (or one kg for fabric lots) of the lot as it was produced. */
    public Footprint perPiece(Lot lot, Footprint total) {
        double units = lot.piecesPerUnit() > 0 ? lot.initialQuantity() * lot.piecesPerUnit() : lot.massKg(lot.initialQuantity());
        return units <= 0 ? Footprint.ZERO : total.times(1.0 / units);
    }

    public String method() {
        return strategies.current().name();
    }
}
