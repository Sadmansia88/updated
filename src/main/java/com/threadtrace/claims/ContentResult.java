package com.threadtrace.claims;

import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;

/**
 * Fibre composition and claim content of a lot, rolled up through its lineage. All fractions are 0..1.
 * recycled / organic are the SUPPORTED fractions (what evidence allows); declared* keep what was claimed.
 */
public record ContentResult(Map<String, Double> composition, double recycled, double organic,
                            double declaredRecycled, double declaredOrganic, double weightKg) {

    public static final ContentResult EMPTY = new ContentResult(Map.of(), 0, 0, 0, 0, 0);

    public record Weighted(ContentResult content, double weight) {
    }

    /** Mass-weighted mean of several contents. Parts without fibre (weight 0 or empty) are ignored. */
    public static ContentResult mix(Collection<Weighted> parts) {
        double total = 0;
        for (Weighted w : parts) {
            if (w.weight() > 0 && w.content().weightKg() >= 0 && !w.content().composition().isEmpty()) {
                total += w.weight();
            }
        }
        if (total <= 0) {
            return EMPTY;
        }
        Map<String, Double> comp = new TreeMap<>();
        double rec = 0, org = 0, drec = 0, dorg = 0;
        for (Weighted w : parts) {
            if (w.weight() <= 0 || w.content().composition().isEmpty()) {
                continue;
            }
            double f = w.weight() / total;
            for (Map.Entry<String, Double> e : w.content().composition().entrySet()) {
                comp.merge(e.getKey(), e.getValue() * f, Double::sum);
            }
            rec += w.content().recycled() * f;
            org += w.content().organic() * f;
            drec += w.content().declaredRecycled() * f;
            dorg += w.content().declaredOrganic() * f;
        }
        return new ContentResult(comp, rec, org, drec, dorg, total);
    }
}
