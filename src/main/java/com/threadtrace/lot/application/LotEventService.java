package com.threadtrace.lot.application;

import com.threadtrace.config.TtProperties;
import com.threadtrace.config.TtProperties.RuleMode;
import com.threadtrace.config.TtProperties.StepCfg;
import com.threadtrace.lot.application.LotCommands.*;
import com.threadtrace.lot.domain.*;
import com.threadtrace.lot.domain.LotModels.LotEvent;
import com.threadtrace.lot.infra.jdbc.EventRepository;
import com.threadtrace.lot.infra.jdbc.LineageRepository;
import com.threadtrace.lot.infra.jdbc.LotRepository;
import com.threadtrace.massbalance.MassBalancePolicy;
import com.threadtrace.massbalance.Violation;
import com.threadtrace.registry.domain.RegistryModels.Brand;
import com.threadtrace.registry.domain.RegistryModels.Party;
import com.threadtrace.registry.domain.RegistryModels.Shipment;
import com.threadtrace.registry.infra.jdbc.RegistryRepository;
import com.threadtrace.shared.Json;
import com.threadtrace.shared.NotFoundException;
import com.threadtrace.shared.RuleViolationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * The write side of lot events (FR2, FR4, FR10). One entry point, four behaviours chosen by the configured
 * step kind, so a new process step needs configuration only (QA5).
 */
@Service
@Transactional
public class LotEventService {
    private static final double EPS = 1e-9;

    private final TtProperties props;
    private final LotRepository lots;
    private final EventRepository events;
    private final LineageRepository lineage;
    private final RegistryRepository registry;
    private final MassBalancePolicy massBalance;
    private final ApplicationEventPublisher publisher;
    private final Clock clock;

    public LotEventService(TtProperties props, LotRepository lots, EventRepository events, LineageRepository lineage,
                           RegistryRepository registry, MassBalancePolicy massBalance,
                           ApplicationEventPublisher publisher, Clock clock) {
        this.props = props;
        this.lots = lots;
        this.events = events;
        this.lineage = lineage;
        this.registry = registry;
        this.massBalance = massBalance;
        this.publisher = publisher;
        this.clock = clock;
    }

    public RecordedEvent record(RecordEvent cmd, String actor) {
        if (cmd.type() == null) {
            throw new IllegalArgumentException("type is required");
        }
        StepCfg step = props.step(cmd.type());
        if (step == null) {
            throw new RuleViolationException("UNKNOWN_STEP", "Process step '" + cmd.type() + "' is not configured");
        }
        String type = cmd.type().toUpperCase(Locale.ROOT);
        Instant when = (cmd.occurredAt() != null ? cmd.occurredAt() : clock.instant()).truncatedTo(ChronoUnit.MILLIS);
        switch (step.kind()) {
            case RECEIVE:
                return receive(cmd, step, type, when, actor);
            case TRANSFORM:
                return transform(cmd, step, type, when, actor);
            case SHIP:
                return ship(cmd, type, when, actor);
            default:
                return correct(cmd, type, when, actor);
        }
    }

    // ------------------------------------------------------------------ RECEIVE
    private RecordedEvent receive(RecordEvent cmd, StepCfg step, String type, Instant when, String actor) {
        List<OutputSpec> outputs = cmd.outputsOrEmpty();
        if (outputs.isEmpty()) {
            throw new RuleViolationException("NO_OUTPUT", "A receive event needs at least one lot");
        }
        Party supplier = registry.partyByCode(String.valueOf(cmd.supplierCode()))
                .orElseThrow(() -> new NotFoundException("Unknown supplier " + cmd.supplierCode()));
        if (!"SUPPLIER".equals(supplier.kind())) {
            throw new RuleViolationException("NOT_A_SUPPLIER", cmd.supplierCode() + " is not a supplier");
        }
        Brand brand = registry.brandByCode(String.valueOf(cmd.brandCode()))
                .orElseThrow(() -> new NotFoundException("Unknown brand " + cmd.brandCode()));
        Long facilityId = facilityId(cmd.facilityCode());
        Long lineId = lineId(cmd.lineCode());
        String group = UUID.randomUUID().toString();
        List<String> codes = new ArrayList<>();
        List<Long> ids = new ArrayList<>();
        for (OutputSpec spec : outputs) {
            Prepared pr = prepare(spec, step, Unit.KG);
            requireNewCode(spec.lotCode());
            long lotId = lots.insert(spec.lotCode(), pr.kind, pr.unit, pr.unitMassKg, pr.piecesPerUnit,
                    spec.quantity(), brand.id(), spec.styleCode(), supplier.id(), facilityId, type, attributes(spec));
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("supplier", supplier.code());
            payload.put("brand", brand.code());
            payload.put("note", cmd.note());
            append(lotId, spec.lotCode(), type, when, spec.quantity(), pr.unit.name(), facilityId, lineId, actor,
                    group, Json.write(payload), "", null);
            codes.add(spec.lotCode());
            ids.add(lotId);
        }
        publisher.publishEvent(new LotEventRecorded(type, ids, null));
        return new RecordedEvent(type, group, codes, List.of());
    }

    // ------------------------------------------------------------------ TRANSFORM (cut, sew, wash, merge, split, pack ...)
    private RecordedEvent transform(RecordEvent cmd, StepCfg step, String type, Instant when, String actor) {
        List<InputRef> refs = cmd.inputsOrEmpty();
        List<OutputSpec> outputs = cmd.outputsOrEmpty();
        if (refs.isEmpty()) {
            throw new RuleViolationException("NO_INPUT", type + " needs at least one input lot");
        }
        if (outputs.isEmpty()) {
            throw new RuleViolationException("NO_OUTPUT", type + " needs at least one output lot");
        }

        // 1. inputs: must exist, be usable, have enough left, and belong to one brand
        Map<String, Lot> inputLots = new LinkedHashMap<>();
        Map<String, Double> consumed = new LinkedHashMap<>();
        Long brandId = null;
        boolean firstInput = true;
        Set<String> styles = new HashSet<>();
        double massIn = 0;
        for (InputRef ref : refs) {
            Lot lot = lots.byCode(ref.lotCode())
                    .orElseThrow(() -> new RuleViolationException("UNKNOWN_LOT", "Unknown input lot " + ref.lotCode()));
            if (inputLots.containsKey(lot.code())) {
                throw new RuleViolationException("DUPLICATE_INPUT", "Input lot " + lot.code() + " is listed twice");
            }
            if (ref.quantity() <= 0) {
                throw new RuleViolationException("INVALID_QUANTITY", "Quantity of " + lot.code() + " must be positive");
            }
            lot.state().checkCanConsume(lot.code());
            if (ref.quantity() > lot.remaining() + EPS) {
                throw new RuleViolationException("OVER_CONSUMPTION", String.format(Locale.ROOT,
                        "Lot %s has only %.3f %s left, %.3f requested", lot.code(), lot.remaining(),
                        lot.unit(), ref.quantity()));
            }
            if (firstInput) {
                brandId = lot.brandId();
                firstInput = false;
            } else if (!Objects.equals(brandId, lot.brandId())) {
                throw new RuleViolationException("CROSS_BRAND", "Lots of different brands cannot be combined");
            }
            if (lot.styleCode() != null) {
                styles.add(lot.styleCode());
            }
            inputLots.put(lot.code(), lot);
            consumed.put(lot.code(), ref.quantity());
            massIn += lot.massKg(ref.quantity());
        }

        // 2. outputs
        List<Prepared> prepared = new ArrayList<>();
        Set<String> outCodes = new HashSet<>();
        double massOut = 0;
        for (OutputSpec spec : outputs) {
            if (!outCodes.add(spec.lotCode())) {
                throw new RuleViolationException("DUPLICATE_OUTPUT", "Output lot " + spec.lotCode() + " is listed twice");
            }
            requireNewCode(spec.lotCode());
            Prepared pr = prepare(spec, step, Unit.PIECE);
            prepared.add(pr);
            massOut += pr.massKg(spec.quantity());
        }

        // 3. mass balance (FR4): block or flag, as configured
        List<Violation> violations = massBalance.evaluate(type, step, massIn, massOut);
        if (!violations.isEmpty() && step.mode() == RuleMode.BLOCK) {
            throw new RuleViolationException(violations.get(0).code(),
                    violations.stream().map(Violation::message).collect(Collectors.joining("; ")));
        }

        // 4. write: output lots, hash-chained events, lineage edges
        Long facilityId = facilityId(cmd.facilityCode());
        Long lineId = lineId(cmd.lineCode());
        String group = UUID.randomUUID().toString();
        String inputsCanonical = inputsCanonical(inputLots, consumed);
        String commonStyle = styles.size() == 1 ? styles.iterator().next() : null;
        List<String> codes = new ArrayList<>();
        List<Long> ids = new ArrayList<>();
        List<ProcessDataCaptured.OutputShare> shares = new ArrayList<>();
        long firstEventId = -1;
        for (Prepared pr : prepared) {
            OutputSpec spec = pr.spec;
            String style = spec.styleCode() != null ? spec.styleCode() : commonStyle;
            long lotId = lots.insert(spec.lotCode(), pr.kind, pr.unit, pr.unitMassKg, pr.piecesPerUnit,
                    spec.quantity(), brandId, style, null, facilityId, type, attributes(spec));
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("note", cmd.note());
            long eventId = append(lotId, spec.lotCode(), type, when, spec.quantity(), pr.unit.name(), facilityId,
                    lineId, actor, group, Json.write(payload), inputsCanonical, null);
            if (firstEventId < 0) {
                firstEventId = eventId;
            }
            double share = pr.massKg(spec.quantity()) / massOut;
            for (Map.Entry<String, Lot> in : inputLots.entrySet()) {
                Lot lot = in.getValue();
                double qty = consumed.get(in.getKey());
                lineage.insertEdge(eventId, lotId, lot.id(), qty * share, lot.massKg(qty) * share,
                        lot.pieces(qty) * share);
            }
            shares.add(new ProcessDataCaptured.OutputShare(lotId, pr.massKg(spec.quantity()),
                    pr.piecesPerUnit * spec.quantity()));
            codes.add(spec.lotCode());
            ids.add(lotId);
        }
        for (Map.Entry<String, Lot> in : inputLots.entrySet()) {
            Lot lot = in.getValue();
            double left = lot.remaining() - consumed.get(in.getKey());
            left = Math.abs(left) < EPS ? 0 : left;
            lots.updateProjection(lot.id(), left, lot.state().afterConsumption(left));
        }
        List<Flag> flags = new ArrayList<>();
        for (Violation v : violations) {
            events.addFlag(firstEventId, v.code(), v.message());
            flags.add(new Flag(v.code(), v.message()));
        }
        ProcessData pd = cmd.process();
        if (pd != null) {
            publisher.publishEvent(new ProcessDataCaptured(shares, pd.waterLitres(), pd.energyKwh(),
                    pd.energyFactor(), pd.materialKg(), pd.materialFactor()));
        }
        publisher.publishEvent(new LotEventRecorded(type, ids, null));
        return new RecordedEvent(type, group, codes, flags);
    }

    // ------------------------------------------------------------------ SHIP
    private RecordedEvent ship(RecordEvent cmd, String type, Instant when, String actor) {
        List<InputRef> refs = cmd.inputsOrEmpty();
        if (refs.isEmpty()) {
            throw new RuleViolationException("NO_INPUT", "A ship event needs at least one lot");
        }
        Shipment shipment = registry.shipmentByRef(String.valueOf(cmd.shipmentRef()))
                .orElseThrow(() -> new NotFoundException("Unknown shipment " + cmd.shipmentRef()));
        Long facilityId = facilityId(cmd.facilityCode());
        String group = UUID.randomUUID().toString();
        List<String> codes = new ArrayList<>();
        List<Long> ids = new ArrayList<>();
        for (InputRef ref : refs) {
            Lot lot = lots.byCode(ref.lotCode())
                    .orElseThrow(() -> new RuleViolationException("UNKNOWN_LOT", "Unknown lot " + ref.lotCode()));
            lot.state().checkCanShip(lot.code());
            if (!Objects.equals(lot.brandId(), shipment.brandId())) {
                throw new RuleViolationException("CROSS_BRAND", "Lot " + lot.code() + " belongs to another brand");
            }
            if (ref.quantity() <= 0 || ref.quantity() > lot.remaining() + EPS) {
                throw new RuleViolationException("OVER_CONSUMPTION", String.format(Locale.ROOT,
                        "Lot %s has %.3f left, cannot ship %.3f", lot.code(), lot.remaining(), ref.quantity()));
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("shipment", shipment.ref());
            payload.put("note", cmd.note());
            append(lot.id(), lot.code(), type, when, ref.quantity(), lot.unit().name(), facilityId, null, actor,
                    group, Json.write(payload), "", null);
            lots.addShipmentItem(shipment.id(), lot.id(), ref.quantity());
            double left = lot.remaining() - ref.quantity();
            left = Math.abs(left) < EPS ? 0 : left;
            lots.updateProjection(lot.id(), left, lot.state().afterShipment(left));
            codes.add(lot.code());
            ids.add(lot.id());
        }
        publisher.publishEvent(new LotEventRecorded(type, ids, shipment.ref()));
        return new RecordedEvent(type, group, codes, List.of());
    }

    // ------------------------------------------------------------------ CORRECTION
    private RecordedEvent correct(RecordEvent cmd, String type, Instant when, String actor) {
        List<InputRef> refs = cmd.inputsOrEmpty();
        if (refs.size() != 1 || cmd.correctedQuantity() == null) {
            throw new RuleViolationException("INVALID_CORRECTION",
                    "A correction names exactly one lot and a correctedQuantity");
        }
        Lot lot = lots.byCode(refs.get(0).lotCode())
                .orElseThrow(() -> new RuleViolationException("UNKNOWN_LOT", "Unknown lot " + refs.get(0).lotCode()));
        double q = cmd.correctedQuantity();
        if (q < 0 || q > lot.initialQuantity() + EPS) {
            throw new RuleViolationException("INVALID_CORRECTION", "Corrected quantity must be between 0 and "
                    + lot.initialQuantity());
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("note", cmd.note());
        payload.put("previousRemaining", lot.remaining());
        String group = UUID.randomUUID().toString();
        append(lot.id(), lot.code(), type, when, q, lot.unit().name(), null, null, actor, group,
                Json.write(payload), "", cmd.correctsEventId());
        LotStatus status = q <= EPS ? LotStatus.CONSUMED
                : (lot.status() == LotStatus.CONSUMED ? LotStatus.ACTIVE : lot.status());
        lots.updateProjection(lot.id(), q, status);
        publisher.publishEvent(new LotEventRecorded(type, List.of(lot.id()), null));
        return new RecordedEvent(type, group, List.of(lot.code()), List.of());
    }

    // ------------------------------------------------------------------ helpers
    /** Appends one event to the lot's hash chain (FR10). */
    private long append(long lotId, String lotCode, String type, Instant when, double quantity, String unit,
                        Long facilityId, Long lineId, String actor, String group, String payload, String inputs,
                        Long correctsEventId) {
        int seq = events.nextSeq(lotId);
        String prev = events.headHash(lotId);
        String hash = HashChain.hash(prev, lotCode, seq, type, when.toEpochMilli(), quantity, unit, inputs, payload);
        return events.insert(new LotEvent(0, lotId, seq, type, when, quantity, unit, facilityId, lineId, actor,
                group, payload, inputs, prev, hash, correctsEventId));
    }

    /** Input lots with the head hash of each one's chain at this moment: links the chains together. */
    private String inputsCanonical(Map<String, Lot> inputLots, Map<String, Double> consumed) {
        return new TreeMap<>(inputLots).entrySet().stream()
                .map(e -> e.getKey() + ":" + consumed.get(e.getKey()) + ":" + events.headHash(e.getValue().id()))
                .collect(Collectors.joining(";"));
    }

    private void requireNewCode(String code) {
        if (code == null || code.isBlank()) {
            throw new RuleViolationException("INVALID_LOT", "Lot code is required");
        }
        if (lots.exists(code)) {
            throw new RuleViolationException("DUPLICATE_LOT", "Lot " + code + " already exists");
        }
    }

    private Map<String, Object> attributes(OutputSpec spec) {
        return spec.attributes() == null ? new LinkedHashMap<>() : new LinkedHashMap<>(spec.attributes());
    }

    private Long facilityId(String code) {
        if (code == null) {
            return null;
        }
        return registry.partyByCode(code).orElseThrow(() -> new NotFoundException("Unknown facility " + code)).id();
    }

    private Long lineId(String code) {
        if (code == null) {
            return null;
        }
        return registry.lineByCode(code).orElseThrow(() -> new NotFoundException("Unknown line " + code)).id();
    }

    private Prepared prepare(OutputSpec spec, StepCfg step, Unit fallbackUnit) {
        if (spec.quantity() <= 0) {
            throw new RuleViolationException("INVALID_QUANTITY", "Quantity of " + spec.lotCode() + " must be positive");
        }
        String unitName = spec.unit() != null ? spec.unit() : step.outputUnit();
        Unit unit = unitName == null ? fallbackUnit : Unit.valueOf(unitName.toUpperCase(Locale.ROOT));
        double unitMass = unit == Unit.KG ? 1.0 : require(spec.unitMassKg(), "unitMassKg", spec.lotCode());
        double ppu = unit == Unit.KG ? 0.0 : unit == Unit.PIECE ? 1.0
                : require(spec.piecesPerUnit(), "piecesPerUnit", spec.lotCode());
        String kind = spec.kind() != null ? spec.kind() : step.outputKind() != null ? step.outputKind() : "LOT";
        return new Prepared(spec, kind, unit, unitMass, ppu);
    }

    private static double require(Double v, String field, String lot) {
        if (v == null || v <= 0) {
            throw new RuleViolationException("INVALID_LOT", field + " is required and positive for " + lot);
        }
        return v;
    }

    private static final class Prepared {
        final OutputSpec spec;
        final String kind;
        final Unit unit;
        final double unitMassKg;
        final double piecesPerUnit;

        Prepared(OutputSpec spec, String kind, Unit unit, double unitMassKg, double piecesPerUnit) {
            this.spec = spec;
            this.kind = kind;
            this.unit = unit;
            this.unitMassKg = unitMassKg;
            this.piecesPerUnit = piecesPerUnit;
        }

        double massKg(double quantity) {
            return quantity * unitMassKg;
        }
    }
}
