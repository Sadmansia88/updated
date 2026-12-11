package com.threadtrace.footprint.application;

import com.threadtrace.config.TtProperties;
import com.threadtrace.footprint.domain.AllocationStrategy;
import com.threadtrace.footprint.domain.Footprint;
import com.threadtrace.footprint.infra.jdbc.ProcessRecordRepository;
import com.threadtrace.footprint.infra.jdbc.ProcessRecordRepository.ProcessRec;
import com.threadtrace.lot.domain.*;

import java.util.HashMap;
import java.util.Map;

/**
 * Visitor over the lineage composite (FR6): a lot's footprint is its own process records plus, for each parent,
 * the parent's footprint times the share this lot took from that parent.
 */
public class FootprintVisitor implements LineageVisitor<Footprint> {
    private final ProcessRecordRepository records;
    private final TtProperties props;
    private final AllocationStrategy strategy;
    private final Map<Long, Footprint> memo = new HashMap<>();

    public FootprintVisitor(ProcessRecordRepository records, TtProperties props, AllocationStrategy strategy) {
        this.records = records;
        this.props = props;
        this.strategy = strategy;
    }

    @Override
    public Footprint visitSource(SourceLot source) {
        return memo.computeIfAbsent(source.lot().id(), id -> own(id));
    }

    @Override
    public Footprint visitDerived(DerivedLot derived) {
        Footprint known = memo.get(derived.lot().id());
        if (known != null) {
            return known;
        }
        Footprint total = own(derived.lot().id());
        for (LineageLink link : derived.links()) {
            double denominator = strategy.weight(link.parentTotalMassKg(), link.parentTotalPieces());
            if (denominator <= 0) {
                continue;
            }
            double share = strategy.weight(link.edge().massKg(), link.edge().pieces()) / denominator;
            total = total.plus(link.parent().accept(this).times(share));
        }
        memo.put(derived.lot().id(), total);
        return total;
    }

    private Footprint own(long lotId) {
        Footprint sum = Footprint.ZERO;
        for (ProcessRec r : records.ofLot(lotId)) {
            double co2e = r.energyKwh() * props.factor(r.energyFactor()) + r.materialKg() * props.factor(r.materialFactor());
            sum = sum.plus(new Footprint(r.waterL(), r.energyKwh(), co2e));
        }
        return sum;
    }
}
