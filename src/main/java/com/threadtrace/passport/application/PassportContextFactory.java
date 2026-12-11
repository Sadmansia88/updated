package com.threadtrace.passport.application;

import com.threadtrace.audit.application.Finding;
import com.threadtrace.audit.application.ProblemScanner;
import com.threadtrace.claims.ClaimEvaluator;
import com.threadtrace.claims.ContentResult;
import com.threadtrace.claims.ContentVisitor;
import com.threadtrace.evidence.domain.Evidence;
import com.threadtrace.evidence.infra.jdbc.EvidenceRepository;
import com.threadtrace.footprint.application.FootprintService;
import com.threadtrace.footprint.application.FootprintVisitor;
import com.threadtrace.footprint.domain.Footprint;
import com.threadtrace.integrity.application.IntegrityService;
import com.threadtrace.lot.application.LineageBuilder;
import com.threadtrace.lot.application.TraceService;
import com.threadtrace.lot.domain.LineageComponent;
import com.threadtrace.lot.domain.LineageWalker;
import com.threadtrace.lot.domain.Lot;
import com.threadtrace.lot.domain.LotModels.LotEvent;
import com.threadtrace.lot.domain.LotModels.ShipmentItem;
import com.threadtrace.lot.infra.jdbc.EventRepository;
import com.threadtrace.lot.infra.jdbc.LotRepository;
import com.threadtrace.passport.application.PassportContext.ShippedLot;
import com.threadtrace.registry.domain.RegistryModels.*;
import com.threadtrace.registry.infra.jdbc.RegistryRepository;
import com.threadtrace.shared.NotFoundException;
import com.threadtrace.shared.RuleViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/** Loads the lineage of the shipped cartons once and computes content, footprint, evidence and integrity. */
@Component
@Transactional(readOnly = true)
public class PassportContextFactory {
    private final RegistryRepository registry;
    private final LotRepository lots;
    private final EventRepository events;
    private final EvidenceRepository evidence;
    private final LineageBuilder lineage;
    private final ClaimEvaluator claims;
    private final FootprintService footprint;
    private final IntegrityService integrity;
    private final ProblemScanner scanner;

    public PassportContextFactory(RegistryRepository registry, LotRepository lots, EventRepository events,
                                  EvidenceRepository evidence, LineageBuilder lineage, ClaimEvaluator claims,
                                  FootprintService footprint, IntegrityService integrity, ProblemScanner scanner) {
        this.registry = registry;
        this.lots = lots;
        this.events = events;
        this.evidence = evidence;
        this.lineage = lineage;
        this.claims = claims;
        this.footprint = footprint;
        this.integrity = integrity;
        this.scanner = scanner;
    }

    public PassportContext build(String shipmentRef, String styleCode, LocalDate asOf) {
        Shipment shipment = registry.shipmentByRef(shipmentRef)
                .orElseThrow(() -> new NotFoundException("Unknown shipment " + shipmentRef));
        Style style = registry.styleByCode(styleCode)
                .orElseThrow(() -> new NotFoundException("Unknown style " + styleCode));
        Brand brand = registry.brandById(shipment.brandId())
                .orElseThrow(() -> new NotFoundException("Unknown brand of shipment " + shipmentRef));
        if (style.brandId() != shipment.brandId()) {
            throw new RuleViolationException("CROSS_BRAND", "Style " + styleCode + " does not belong to the shipment's brand");
        }
        List<ShipmentItem> shipped = lots.shipmentItems(shipment.id()).stream()
                .filter(i -> styleCode.equals(i.lot().styleCode())).toList();
        if (shipped.isEmpty()) {
            throw new NotFoundException("Shipment " + shipmentRef + " contains no lots of style " + styleCode);
        }

        ContentVisitor contentVisitor = new ContentVisitor(claims, asOf);
        FootprintVisitor footprintVisitor = footprint.newVisitor();
        List<ShippedLot> items = new ArrayList<>();
        List<ContentResult.Weighted> contents = new ArrayList<>();
        Map<Long, Lot> ancestry = new LinkedHashMap<>();
        Footprint footprintSum = Footprint.ZERO;
        double pieces = 0;
        for (ShipmentItem item : shipped) {
            Lot lot = item.lot();
            LineageComponent root = lineage.buildBackward(lot, TraceService.MAX_DEPTH);
            ContentResult content = root.accept(contentVisitor);
            Footprint perPiece = footprint.perPiece(lot, root.accept(footprintVisitor));
            double itemPieces = lot.pieces(item.quantity());
            contents.add(new ContentResult.Weighted(content, lot.massKg(item.quantity())));
            footprintSum = footprintSum.plus(perPiece.times(itemPieces));
            pieces += itemPieces;
            items.add(new ShippedLot(lot, item.quantity(), itemPieces));
            ancestry.putAll(LineageWalker.collect(root));
        }
        ContentResult content = ContentResult.mix(contents);
        Footprint perPiece = pieces > 0 ? footprintSum.times(1.0 / pieces) : Footprint.ZERO;

        Set<Long> lotIds = ancestry.keySet();
        List<LotEvent> lotEvents = events.byLots(lotIds);
        Set<Long> partyIds = new HashSet<>();
        for (Lot l : ancestry.values()) {
            if (l.supplierId() != null) {
                partyIds.add(l.supplierId());
            }
        }
        for (LotEvent e : lotEvents) {
            if (e.facilityId() != null) {
                partyIds.add(e.facilityId());
            }
        }
        Map<Long, Party> parties = registry.partiesByIds(partyIds).stream()
                .collect(Collectors.toMap(Party::id, p -> p));
        Set<Long> supplierIds = ancestry.values().stream().map(Lot::supplierId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        List<Evidence> validEvidence = evidence.forScopes(lotIds, supplierIds).stream()
                .filter(e -> e.validAt(asOf)).toList();
        List<Finding> findings = scanner.forLots(ancestry.values(), asOf);
        Map<String, String> heads = integrity.heads(ancestry.values());
        return new PassportContext(shipment, style, brand, asOf, items, ancestry, lotEvents, parties, validEvidence,
                content, perPiece, footprint.method(), pieces, findings, heads, integrity.rootHash(heads));
    }
}
