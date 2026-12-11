package com.threadtrace.footprint;

import com.threadtrace.footprint.domain.ByMassAllocation;
import com.threadtrace.footprint.domain.ByPieceCountAllocation;
import com.threadtrace.footprint.domain.Footprint;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AllocationStrategyTest {
    @Test
    void massStrategyWeighsByKilograms() {
        assertEquals(12.5, new ByMassAllocation().weight(12.5, 40), 1e-9);
    }

    @Test
    void pieceStrategyWeighsByPieces() {
        assertEquals(40, new ByPieceCountAllocation().weight(12.5, 40), 1e-9);
    }

    @Test
    void footprintAddsAndScales() {
        Footprint f = new Footprint(10, 20, 30).plus(new Footprint(1, 2, 3)).times(2);
        assertEquals(22, f.waterLitres(), 1e-9);
        assertEquals(44, f.energyKwh(), 1e-9);
        assertEquals(66, f.co2eKg(), 1e-9);
    }
}
