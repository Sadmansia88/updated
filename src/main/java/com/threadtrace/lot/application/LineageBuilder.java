package com.threadtrace.lot.application;

import com.threadtrace.lot.domain.*;
import com.threadtrace.lot.domain.LotModels.Edge;
import com.threadtrace.lot.infra.jdbc.LineageRepository;
import com.threadtrace.lot.infra.jdbc.LotRepository;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Builds the Composite lineage structure of a lot from the edge table (one recursive query, then in memory). */
@Component
public class LineageBuilder {
    private final LineageRepository lineage;
    private final LotRepository lots;

    public LineageBuilder(LineageRepository lineage, LotRepository lots) {
        this.lineage = lineage;
        this.lots = lots;
    }

    public LineageComponent buildBackward(Lot root, int maxDepth) {
        List<Edge> edges = lineage.backward(root.id(), maxDepth);
        Map<Long, List<Edge>> byChild = edges.stream().collect(Collectors.groupingBy(Edge::childLotId));
        Set<Long> ids = new HashSet<>();
        Set<Long> parents = new HashSet<>();
        ids.add(root.id());
        for (Edge e : edges) {
            ids.add(e.parentLotId());
            ids.add(e.childLotId());
            parents.add(e.parentLotId());
        }
        Map<Long, Lot> byId = lots.byIds(ids).stream().collect(Collectors.toMap(Lot::id, Function.identity()));
        byId.put(root.id(), root);
        Map<Long, double[]> totals = lineage.parentTotals(parents);
        return node(root.id(), byChild, byId, totals, new HashMap<>(), new HashSet<>());
    }

    private LineageComponent node(long id, Map<Long, List<Edge>> byChild, Map<Long, Lot> lotsById,
                                  Map<Long, double[]> totals, Map<Long, LineageComponent> memo, Set<Long> visiting) {
        LineageComponent known = memo.get(id);
        if (known != null) {
            return known;
        }
        if (!visiting.add(id)) {
            throw new IllegalStateException("Cycle in lineage at lot " + id);
        }
        Lot lot = lotsById.get(id);
        List<Edge> incoming = byChild.getOrDefault(id, List.of());
        LineageComponent result;
        if (incoming.isEmpty()) {
            result = new SourceLot(lot);
        } else {
            List<LineageLink> links = new ArrayList<>();
            for (Edge e : incoming) {
                double[] t = totals.getOrDefault(e.parentLotId(), new double[]{e.massKg(), e.pieces()});
                links.add(new LineageLink(node(e.parentLotId(), byChild, lotsById, totals, memo, visiting), e,
                        t[0], t[1]));
            }
            result = new DerivedLot(lot, links);
        }
        visiting.remove(id);
        memo.put(id, result);
        return result;
    }
}
