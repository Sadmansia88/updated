package com.threadtrace.footprint.domain;

public class ByMassAllocation implements AllocationStrategy {
    @Override
    public String name() {
        return "MASS";
    }

    @Override
    public double weight(double massKg, double pieces) {
        return massKg;
    }
}
