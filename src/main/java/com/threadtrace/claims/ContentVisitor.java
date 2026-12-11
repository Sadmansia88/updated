package com.threadtrace.claims;

import com.threadtrace.lot.domain.*;
import com.threadtrace.shared.ClaimType;

import java.time.LocalDate;
import java.util.*;

/**
 * Visitor over the lineage (FR4): composition and recycled / organic content flow from source lots to
 * finished goods by mass. Because every step is a weighted mean of supported parent fractions,
 * a derived lot can never carry more recycled or organic content than its certified inputs.
 */
public class ContentVisitor implements LineageVisitor<ContentResult> {
    private final ClaimEvaluator evaluator;
    private final LocalDate asOf;
    private final Map<Long, ContentResult> memo = new HashMap<>();

    public ContentVisitor(ClaimEvaluator evaluator, LocalDate asOf) {
        this.evaluator = evaluator;
        this.asOf = asOf;
    }

    @Override
    public ContentResult visitSource(SourceLot source) {
        Lot lot = source.lot();
        ContentResult known = memo.get(lot.id());
        if (known != null) {
            return known;
        }
        ContentResult result = ContentResult.EMPTY;
        if (lot.fibre()) {
            Map<String, Double> composition = new TreeMap<>();
            Object raw = lot.attributes().get("composition");
            if (raw instanceof Map) {
                for (Map.Entry<?, ?> e : ((Map<?, ?>) raw).entrySet()) {
                    if (e.getValue() instanceof Number) {
                        composition.put(String.valueOf(e.getKey()), ((Number) e.getValue()).doubleValue());
                    }
                }
            }
            if (!composition.isEmpty()) {
                ClaimEvaluator.Supported rec = evaluator.evaluate(lot, ClaimType.RECYCLED, asOf);
                ClaimEvaluator.Supported org = evaluator.evaluate(lot, ClaimType.ORGANIC, asOf);
                result = new ContentResult(composition, rec.supportedFraction(), org.supportedFraction(),
                        rec.declaredFraction(), org.declaredFraction(), lot.massKg(lot.initialQuantity()));
            }
        }
        memo.put(lot.id(), result);
        return result;
    }

    @Override
    public ContentResult visitDerived(DerivedLot derived) {
        ContentResult known = memo.get(derived.lot().id());
        if (known != null) {
            return known;
        }
        List<ContentResult.Weighted> parts = new ArrayList<>();
        for (LineageLink link : derived.links()) {
            ContentResult parent = link.parent().accept(this);
            parts.add(new ContentResult.Weighted(parent, link.edge().massKg()));
        }
        ContentResult result = ContentResult.mix(parts);
        memo.put(derived.lot().id(), result);
        return result;
    }
}
