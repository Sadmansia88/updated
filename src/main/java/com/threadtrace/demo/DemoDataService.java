package com.threadtrace.demo;

import com.threadtrace.evidence.application.EvidenceService;
import com.threadtrace.evidence.application.EvidenceService.AttachEvidence;
import com.threadtrace.lot.application.LotCommands.InputRef;
import com.threadtrace.lot.application.LotCommands.OutputSpec;
import com.threadtrace.lot.application.LotCommands.ProcessData;
import com.threadtrace.lot.application.LotCommands.RecordEvent;
import com.threadtrace.lot.application.LotEventService;
import com.threadtrace.lot.domain.Unit;
import com.threadtrace.lot.infra.jdbc.LotRepository;
import com.threadtrace.registry.application.RegistryService;
import com.threadtrace.registry.domain.RegistryModels.Party;
import com.threadtrace.registry.infra.jdbc.RegistryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * A seeded dataset with PLANTED problems (QA2). Dates are relative to "today", so the planted problems stay true
 * whenever the demo is loaded:
 * <ul>
 *   <li>NJ-200 (NORDIC): recycled content declared 50% but the certificate only covers 20% (over-claim)</li>
 *   <li>BJ-300 (BERLINE): the organic certificate expired ten days ago</li>
 *   <li>BJ-300 cutting lost 15% of the fabric, the limit is 12% (flagged)</li>
 *   <li>ORPHAN-1: a lot that appeared without any production history</li>
 * </ul>
 * NJ-100 (NORDIC) is clean. The factory's address and worker count and the supplier price are the confidential values
 * the confidentiality scan (QA3) must never find in a public response.
 */
@Service
public class DemoDataService {
    public static final String CONF_ADDRESS = "SECRET-ADDR Plot 12 Tongi Industrial Area";
    public static final int CONF_WORKERS = 1357;
    public static final double CONF_PRICE = 7.31;

    private final RegistryService registry;
    private final RegistryRepository registryRepo;
    private final LotEventService events;
    private final EvidenceService evidence;
    private final LotRepository lots;
    private final Clock clock;

    public DemoDataService(RegistryService registry, RegistryRepository registryRepo, LotEventService events,
                           EvidenceService evidence, LotRepository lots, Clock clock) {
        this.registry = registry;
        this.registryRepo = registryRepo;
        this.events = events;
        this.evidence = evidence;
        this.lots = lots;
        this.clock = clock;
    }

    /** Idempotent: does nothing when the demo brands already exist. */
    @Transactional
    public boolean load() {
        if (registryRepo.brandByCode("NORDIC").isPresent()) {
            return false;
        }
        LocalDate today = LocalDate.now(clock);
        registry.createBrand("NORDIC", "Nordic Threads");
        registry.createBrand("BERLINE", "Berline Basics");
        registry.createParty(new Party(0, "FABMILL-1", "Meghna Fabric Mill", "SUPPLIER", "FABRIC_MILL", "Bangladesh",
                "Narayanganj", "Mill road 7, Narayanganj", 410, null, null));
        registry.createParty(new Party(0, "SPIN-CO", "Shanghai Recycled Yarns", "SUPPLIER", "SPINNING_MILL", "China",
                "Shanghai", "Yarn street 3, Shanghai", 230, null, null));
        registry.createParty(new Party(0, "DHK-FAC", "Rahim Garments Ltd", "FACTORY", null, "Bangladesh", "Gazipur",
                CONF_ADDRESS, CONF_WORKERS, null, null));
        registry.createLine("DHK-FAC", "L1", "Line 1");
        registry.createLine("DHK-FAC", "L2", "Line 2");
        registry.createStyle("NJ-100", "NORDIC", "Organic tee", "Wash at 30 C, do not tumble dry",
                "Repair kit and patches offered through the Nordic Threads repair programme", "Take back to any Nordic Threads store");
        registry.createStyle("NJ-200", "NORDIC", "Recycled hoodie", "Wash at 30 C", "Repair partner network",
                "Take-back for fibre recycling");
        registry.createStyle("BJ-300", "BERLINE", "Organic shirt", "Wash at 40 C", "Local tailors", "Textile collection");
        registry.createShipment("SHP-001", "NORDIC", "Nordic Threads Stockholm DC", "Sweden", today.minusDays(2));
        registry.createShipment("SHP-002", "NORDIC", "Nordic Threads Stockholm DC", "Sweden", today.minusDays(2));
        registry.createShipment("SHP-003", "BERLINE", "Berline Hamburg DC", "Germany", today.minusDays(1));

        // NJ-100: clean organic tee
        receive("NORDIC", "FABMILL-1", "FAB-ORG-1", 500, Map.of("cotton", 1.0), 100, 0, 4.20, today.minusDays(40));
        certificate("gots", "Control Union", "LOT", "FAB-ORG-1", today.minusDays(100), today.plusDays(265), null, 100.0, null);
        chain("NORDIC", "NJ-100", "FAB-ORG-1", 400, "CUT-ORG-1", 800, "GAR-ORG-1", 790, "CTN-ORG-1", 79, "SHP-001", today.minusDays(35));

        // NJ-200: recycled content over-claimed (declared 50, certified 20)
        receive("NORDIC", "SPIN-CO", "FAB-REC-1", 300, Map.of("polyester", 0.7, "cotton", 0.3), 0, 50, CONF_PRICE, today.minusDays(38));
        certificate("grs", "Textile Exchange", "LOT", "FAB-REC-1", today.minusDays(60), today.plusDays(300), 20.0, null, null);
        chain("NORDIC", "NJ-200", "FAB-REC-1", 300, "CUT-REC-1", 640, "GAR-REC-1", 630, "CTN-REC-1", 63, "SHP-002", today.minusDays(33));

        // BJ-300: expired certificate and a cutting loss of 15 percent
        receive("BERLINE", "FABMILL-1", "FAB-ORG-2", 400, Map.of("cotton", 1.0), 100, 0, 4.60, today.minusDays(37));
        certificate("gots", "Control Union", "LOT", "FAB-ORG-2", today.minusDays(400), today.minusDays(10), null, 100.0, null);
        chain("BERLINE", "BJ-300", "FAB-ORG-2", 400, "CUT-ORG-2", 800, "GAR-ORG-2", 790, "CTN-ORG-2", 79, "SHP-003", today.minusDays(31));

        // An orphan lot: exists, has stock, but no event ever produced it
        lots.insert("ORPHAN-1", "GARMENT", Unit.PIECE, 0.45, 1.0, 120,
                registryRepo.brandByCode("BERLINE").orElseThrow().id(), "BJ-300", null,
                registryRepo.partyByCode("DHK-FAC").orElseThrow().id(), "SEW", Map.of());
        return true;
    }

    private void receive(String brand, String supplier, String lot, double kg, Map<String, Object> composition,
                         double organicPct, double recycledPct, double unitPrice, LocalDate day) {
        Map<String, Object> attrs = new java.util.LinkedHashMap<>();
        attrs.put("composition", composition);
        attrs.put("unitPrice", unitPrice);
        if (organicPct > 0) {
            attrs.put("declaredOrganicPct", organicPct);
        }
        if (recycledPct > 0) {
            attrs.put("declaredRecycledPct", recycledPct);
        }
        events.record(new RecordEvent("receive", at(day), null, null, supplier, brand, null, null,
                List.of(new OutputSpec(lot, null, "KG", kg, null, null, null, attrs)),
                null, null, null, "demo"), "demo");
    }

    private void certificate(String type, String issuer, String scope, String code, LocalDate from, LocalDate to,
                             Double recycled, Double organic, String result) {
        evidence.attach(new AttachEvidence(type, issuer, scope, code, from, to, recycled, organic, result),
                type + "-" + code + ".pdf", new ByteArrayInputStream(("demo certificate " + code).getBytes(StandardCharsets.UTF_8)));
    }

    /** Cut, sew, pack and ship one style: every step records the event the API would. */
    private void chain(String brand, String style, String fabric, double fabricKg, String cut, double cutPieces,
                       String garment, double garmentPieces, String carton, double cartons, String shipment,
                       LocalDate day) {
        double pieceKg = 0.45;
        if ("BJ-300".equals(style)) {
            pieceKg = 0.425; // 15 percent loss: 800 pieces of 0.425 kg out of 400 kg of fabric
        }
        if ("NJ-200".equals(style)) {
            pieceKg = 0.45;
        }
        events.record(new RecordEvent("cut", at(day), "DHK-FAC", "L1", null, null, null,
                List.of(new InputRef(fabric, fabricKg)),
                List.of(new OutputSpec(cut, null, "PIECE", cutPieces, pieceKg, null, style, Map.of())),
                new ProcessData(null, 40.0, "electricity-bd", null, null), null, null, null), "demo");
        events.record(new RecordEvent("sew", at(day.plusDays(2)), "DHK-FAC", "L2", null, null, null,
                List.of(new InputRef(cut, cutPieces)),
                List.of(new OutputSpec(garment, null, "PIECE", garmentPieces, pieceKg, null, style, Map.of())),
                new ProcessData(null, 120.0, "electricity-bd", null, null), null, null, null), "demo");
        events.record(new RecordEvent("pack", at(day.plusDays(3)), "DHK-FAC", "L1", null, null, null,
                List.of(new InputRef(garment, garmentPieces)),
                List.of(new OutputSpec(carton, null, "CARTON", cartons, pieceKg * 10, 10.0, style, Map.of())),
                null, null, null, null), "demo");
        events.record(new RecordEvent("ship", at(day.plusDays(5)), null, null, null, null, shipment,
                List.of(new InputRef(carton, cartons)), null, null, null, null, null), "demo");
    }

    private static Instant at(LocalDate day) {
        return day.atTime(9, 0).toInstant(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
    }
}
