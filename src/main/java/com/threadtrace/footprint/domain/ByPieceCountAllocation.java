package com.threadtrace.footprint.domain;

/** Shares by piece count; lots measured in kilograms (no pieces) fall back to mass. */
public class ByPieceCountAllocation implements AllocationStrategy {
    @Override
    public String name() {
        return "PIECES";
    }

    @Override
    public double weight(double massKg, double pieces) {
        return pieces > 0 ? pieces : massKg;
    }
}
