package com.threadtrace.lot.domain;

import java.util.List;

/**
 * Published when an event carried process measurements (water, energy, material). The footprint module
 * apportions them over the output lots, so the lot module never depends on footprint code.
 */
public record ProcessDataCaptured(List<OutputShare> outputs, Double waterLitres, Double energyKwh,
                                  String energyFactor, Double materialKg, String materialFactor) {

    public record OutputShare(long lotId, double massKg, double pieces) {
    }
}
