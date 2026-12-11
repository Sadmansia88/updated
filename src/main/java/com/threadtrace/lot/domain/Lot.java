package com.threadtrace.lot.domain;

import java.util.Map;

/**
 * Read-model view of a lot. {@code remaining} and {@code status} are projections of the event log.
 * piecesPerUnit: 1 for PIECE, n for a CARTON of n pieces, 0 for KG.
 */
public record Lot(long id, String code, String kind, Unit unit, double unitMassKg, double piecesPerUnit,
                  double initialQuantity, double remaining, LotStatus status, Long brandId, String styleCode,
                  Long supplierId, Long facilityId, String originStep, Map<String, Object> attributes) {

    public double massKg(double quantity) {
        return quantity * unitMassKg;
    }

    public double pieces(double quantity) {
        return quantity * piecesPerUnit;
    }

    /** Trim lots set attribute fibre=false so they do not count in fibre composition. */
    public boolean fibre() {
        return !Boolean.FALSE.equals(attributes.get("fibre"));
    }

    public double attribute(String key) {
        Object v = attributes.get(key);
        return v instanceof Number ? ((Number) v).doubleValue() : 0.0;
    }

    public LotState state() {
        return status.state();
    }
}
