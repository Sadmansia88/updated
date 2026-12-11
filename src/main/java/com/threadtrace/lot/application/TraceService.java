package com.threadtrace.lot.application;

import com.threadtrace.lot.domain.Lot;
import com.threadtrace.lot.domain.LotModels.Edge;
import com.threadtrace.lot.domain.LotModels.ShipmentLink;
import com.threadtrace.lot.infra.jdbc.LineageRepository;
import com.threadtrace.lot.infra.jdbc.EventRepository;
import com.threadtrace.lot.infra.jdbc.LotRepository;
import com.threadtrace.registry.domain.RegistryModels.Party;
import com.threadtrace.registry.infra.jdbc.RegistryRepository;
import com.threadtrace.shared.Caller;
import com.threadtrace.shared.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/** FR3: backward and forward trace with the path shown. Brand callers only ever see their own brand's lots. */
@Service
@Transactional(readOnly = true)
public class TraceService {
    public static final int MAX_DEPTH = 12;
    private static final int MAX_PATHS = 500;

    public record TraceNode(String code, String kind, String unit, double quantity, double remaining, String status,
                            String originStep, int depth, String supplier, String supplierCountry) {
    }

    public record TraceEdge(String parent, String child, double quantity, double massKg) {
    }

    public record ShipmentRef(String lotCode, String shipment, String buyer, String country) {
    }

    public record TraceResult(String root, String direction, List<TraceNode> nodes, List<TraceEdge> edges,
                              List<String> paths, List<String> suppliers, List<ShipmentRef> shipments,
                              long elapsedMicros) {
    }

    public record LotView(String code, String kind, String unit, double initialQuantity, double remaining,
                          String status, String styleCode, String originStep) {
    }

    /** One event of a lot's history as people read it. The payload (which may hold prices) is left out. */
    public record EventView(int seq, String type, Instant occurredAt, double quantity, String unit,
                            String recordedBy, String hash, Long correctsEventId) {
    }

    private final LotRepository lots;
    private final LineageRepository lineage;
    private final RegistryRepository registry;
    private final EventRepository events;

    public TraceService(LotRepository lots, LineageRepository lineage, RegistryRepository registry,
                        EventRepository events) {
        this.lots = lots;
        this.lineage = lineage;
        this.registry = registry;
        this.events = events;
    }

    /** Every lot the caller may see: all of them for factory and auditor, a brand's own lots for a brand. */
    public List<LotView> visibleLots(Caller caller) {
        Map<Long, String> brandCodes = new HashMap<>();
        return lots.all().stream()
                .filter(l -> caller.mayAccessBrand(l.brandId() == null ? null
                        : brandCodes.computeIfAbsent(l.brandId(), id -> registry.brandById(id).map(b -> b.code()).orElse(null))))
                .map(l -> new LotView(l.code(), l.kind(), l.unit().name(), l.initialQuantity(), l.remaining(),
                        l.status().name(), l.styleCode(), l.originStep()))
                .toList();
    }

    /** FR2: the immutable event history of one lot, oldest first, for a caller allowed to see the lot. */
    public List<EventView> history(String code, Caller caller) {
        Lot lot = scoped(code, caller);
        return events.byLot(lot.id()).stream()
                .map(e -> new EventView(e.seq(), e.type(), e.occurredAt(), e.quantity(), e.unit(), e.recordedBy(),
                        e.hash(), e.correctsEventId()))
                .toList();
    }

    public LotView lot(String code, Caller caller) {
        Lot l = scoped(code, caller);
        return new LotView(l.code(), l.kind(), l.unit().name(), l.initialQuantity(), l.remaining(),
                l.status().name(), l.styleCode(), l.originStep());
    }

    public TraceResult backward(String code, Caller caller) {
        long t0 = System.nanoTime();
        Lot root = scoped(code, caller);
        return assemble(root, lineage.backward(root.id(), MAX_DEPTH), true, t0);
    }

    public TraceResult forward(String code, Caller caller) {
        long t0 = System.nanoTime();
        Lot root = scoped(code, caller);
        return assemble(root, lineage.forward(root.id(), MAX_DEPTH), false, t0);
    }

    /** Backward trace of every carton of a style (FR3: "a carton or style back to every source lot"). */
    public TraceResult backwardStyle(String styleCode, Caller caller) {
        long t0 = System.nanoTime();
        List<Lot> cartons = lots.cartonsOfStyle(styleCode).stream()
                .filter(l -> caller.mayAccessBrand(brandCode(l))).toList();
        if (cartons.isEmpty()) {
            throw new NotFoundException("No cartons for style " + styleCode);
        }
        Map<String, TraceNode> nodes = new TreeMap<>();
        Map<String, TraceEdge> edges = new LinkedHashMap<>();
        List<String> paths = new ArrayList<>();
        Set<String> suppliers = new TreeSet<>();
        Map<String, ShipmentRef> shipments = new LinkedHashMap<>();
        for (Lot carton : cartons) {
            TraceResult r = assemble(carton, lineage.backward(carton.id(), MAX_DEPTH), true, t0);
            r.nodes().forEach(n -> nodes.merge(n.code(), n, (a, b) -> a.depth() <= b.depth() ? a : b));
            r.edges().forEach(e -> edges.put(e.parent() + ">" + e.child(), e));
            paths.addAll(r.paths());
            suppliers.addAll(r.suppliers());
            r.shipments().forEach(s -> shipments.put(s.lotCode() + s.shipment(), s));
        }
        return new TraceResult(styleCode, "BACKWARD", new ArrayList<>(nodes.values()), new ArrayList<>(edges.values()),
                paths, new ArrayList<>(suppliers), new ArrayList<>(shipments.values()),
                (System.nanoTime() - t0) / 1000);
    }

    /** Shipment references reached by going forward from any of the given lots. Used to refresh passports. */
    public Set<String> downstreamShipments(Collection<Long> lotIds) {
        Set<Long> all = new HashSet<>(lotIds);
        for (Long id : lotIds) {
            for (Edge e : lineage.forward(id, MAX_DEPTH)) {
                all.add(e.childLotId());
            }
        }
        return lots.shipmentLinks(all).stream().map(ShipmentLink::shipmentRef).collect(Collectors.toCollection(TreeSet::new));
    }

    // ------------------------------------------------------------------ internals
    /** The lot, or NotFound when it does not exist or belongs to a brand the caller may not see. */
    public Lot scopedLot(String code, Caller caller) {
        return scoped(code, caller);
    }

    private Lot scoped(String code, Caller caller) {
        Lot lot = lots.byCode(code).orElseThrow(() -> new NotFoundException("Lot " + code + " not found"));
        if (!caller.mayAccessBrand(brandCode(lot))) {
            throw new NotFoundException("Lot " + code + " not found"); // same answer as a missing lot
        }
        return lot;
    }

    private String brandCode(Lot lot) {
        return lot.brandId() == null ? null : registry.brandById(lot.brandId()).map(b -> b.code()).orElse(null);
    }

    private TraceResult assemble(Lot root, List<Edge> edges, boolean backward, long t0) {
        Set<Long> ids = new LinkedHashSet<>();
        ids.add(root.id());
        Map<Long, Integer> depth = new HashMap<>();
        depth.put(root.id(), 0);
        for (Edge e : edges) {
            long other = backward ? e.parentLotId() : e.childLotId();
            ids.add(other);
            depth.merge(other, e.depth(), Math::min);
        }
        Map<Long, Lot> byId = lots.byIds(ids).stream().collect(Collectors.toMap(Lot::id, l -> l));
        Map<Long, Party> parties = registry.partiesByIds(byId.values().stream()
                .map(Lot::supplierId).filter(Objects::nonNull).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Party::id, p -> p));

        List<TraceNode> nodes = new ArrayList<>();
        for (Lot l : byId.values()) {
            Party s = l.supplierId() == null ? null : parties.get(l.supplierId());
            nodes.add(new TraceNode(l.code(), l.kind(), l.unit().name(), l.initialQuantity(), l.remaining(),
                    l.status().name(), l.originStep(), depth.getOrDefault(l.id(), 0),
                    s == null ? null : s.name(), s == null ? null : s.country()));
        }
        nodes.sort(Comparator.comparingInt(TraceNode::depth).thenComparing(TraceNode::code));

        List<TraceEdge> outEdges = new ArrayList<>();
        Map<Long, List<Long>> adjacency = new HashMap<>();
        for (Edge e : edges) {
            outEdges.add(new TraceEdge(byId.get(e.parentLotId()).code(), byId.get(e.childLotId()).code(),
                    e.quantity(), e.massKg()));
            long from = backward ? e.childLotId() : e.parentLotId();
            long to = backward ? e.parentLotId() : e.childLotId();
            List<Long> next = adjacency.computeIfAbsent(from, k -> new ArrayList<>());
            if (!next.contains(to)) {
                next.add(to);
            }
        }

        List<ShipmentLink> links = lots.shipmentLinks(backward ? List.of(root.id()) : ids);
        Map<Long, List<ShipmentLink>> shipByLot = links.stream().collect(Collectors.groupingBy(ShipmentLink::lotId));
        List<String> paths = new ArrayList<>();
        dfs(root.id(), adjacency, byId, shipByLot, backward ? " <- " : " -> ", new ArrayList<>(), paths);

        List<String> suppliers = nodes.stream().map(TraceNode::supplier).filter(Objects::nonNull)
                .distinct().sorted().toList();
        List<ShipmentRef> shipments = links.stream()
                .map(s -> new ShipmentRef(byId.get(s.lotId()).code(), s.shipmentRef(), s.buyerName(),
                        s.destinationCountry())).toList();
        return new TraceResult(root.code(), backward ? "BACKWARD" : "FORWARD", nodes, outEdges, paths, suppliers,
                shipments, (System.nanoTime() - t0) / 1000);
    }

    private void dfs(long id, Map<Long, List<Long>> adjacency, Map<Long, Lot> byId,
                     Map<Long, List<ShipmentLink>> shipByLot, String arrow, List<String> acc, List<String> out) {
        if (out.size() >= MAX_PATHS) {
            return;
        }
        acc.add(byId.get(id).code());
        List<Long> next = adjacency.getOrDefault(id, List.of());
        if (next.isEmpty()) {
            String path = String.join(arrow, acc);
            List<ShipmentLink> ships = shipByLot.getOrDefault(id, List.of());
            if (ships.isEmpty()) {
                out.add(path);
            } else {
                for (ShipmentLink s : ships) {
                    out.add(path + " => shipment " + s.shipmentRef() + " (" + s.buyerName() + ")");
                }
            }
        } else {
            for (Long n : next) {
                dfs(n, adjacency, byId, shipByLot, arrow, acc, out);
            }
        }
        acc.remove(acc.size() - 1);
    }
}
