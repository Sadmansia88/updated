package com.threadtrace.footprint.application;

import com.threadtrace.config.TtProperties;
import com.threadtrace.footprint.domain.AllocationStrategy;
import com.threadtrace.footprint.domain.ByMassAllocation;
import com.threadtrace.footprint.domain.ByPieceCountAllocation;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/** Picks the configured allocation method (threadtrace.allocation-method). */
@Component
public class AllocationStrategies {
    private final List<AllocationStrategy> all = List.of(new ByMassAllocation(), new ByPieceCountAllocation());
    private final TtProperties props;

    public AllocationStrategies(TtProperties props) {
        this.props = props;
    }

    public AllocationStrategy current() {
        String wanted = props.allocationMethod().toUpperCase(Locale.ROOT);
        return all.stream().filter(s -> s.name().equals(wanted)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Unknown allocation method " + wanted));
    }
}
