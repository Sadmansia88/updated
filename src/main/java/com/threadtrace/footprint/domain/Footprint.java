package com.threadtrace.footprint.domain;

public record Footprint(double waterLitres, double energyKwh, double co2eKg) {
    public static final Footprint ZERO = new Footprint(0, 0, 0);

    public Footprint plus(Footprint o) {
        return new Footprint(waterLitres + o.waterLitres, energyKwh + o.energyKwh, co2eKg + o.co2eKg);
    }

    public Footprint times(double f) {
        return new Footprint(waterLitres * f, energyKwh * f, co2eKg * f);
    }
}
