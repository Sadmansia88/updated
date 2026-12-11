package com.threadtrace.audit.application;

import com.threadtrace.claims.ClaimEvaluator;
import com.threadtrace.claims.ClaimEvaluator.Supported;
import com.threadtrace.config.TtProperties;
import com.threadtrace.evidence.domain.Evidence;
import com.threadtrace.evidence.infra.jdbc.EvidenceRepository;
import com.threadtrace.lot.domain.Lot;
import com.threadtrace.lot.domain.LotModels.EventFlag;
import com.threadtrace.lot.infra.jdbc.EventRepository;
import com.threadtrace.lot.infra.jdbc.LotRepository;
import com.threadtrace.shared.ClaimType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * QA2: finds the planted problems: over-claimed recycled or organic content, expired certificates,
 * unsupported claims, mass-balance violations, orphan lots and failed tests. Used by the audit endpoint
 * and by passport generation (auditor view).
 */
@Service
@Transactional(readOnly = true)
public class ProblemScanner {
    private final TtProperties props;
    private final LotRepository lots;
    private final EventRepository events;
    private final EvidenceRepository evidence;
    private final ClaimEvaluator claims;

    public ProblemScanner(TtProperties props, LotRepository lots, EventRepository events,
                          EvidenceRepository evidence, ClaimEvaluator claims) {
        this.props = props;
        this.lots = lots;
        this.events = events;
        this.evidence = evidence;
        this.claims = claims;
    }

    public List<Finding> scanAll(LocalDate asOf) {
        List<Finding> out = new ArrayList<>();
        for (Lot lot : lots.withSupplier()) {
            out.addAll(claimFindings(lot, asOf));
        }
        events.allFlags().forEach(f -> out.add(flag(f)));
        lots.orphans(props.receiveSteps()).forEach(l -> out.add(orphan(l)));
        evidence.failedTests().forEach(e -> out.add(failedTest(e)));
        return out;
    }

    /** Findings that concern only the given lots (a passport's ancestry). */
    public List<Finding> forLots(Collection<Lot> given, LocalDate asOf) {
        List<Finding> out = new ArrayList<>();
        Set<Long> ids = given.stream().map(Lot::id).collect(Collectors.toSet());
        for (Lot lot : given) {
            if (lot.supplierId() != null) {
                out.addAll(claimFindings(lot, asOf));
            }
        }
        events.flagsOfLots(ids).forEach(f -> out.add(flag(f)));
        lots.orphans(props.receiveSteps()).stream().filter(l -> ids.contains(l.id())).forEach(l -> out.add(orphan(l)));
        Set<Long> suppliers = given.stream().map(Lot::supplierId).filter(Objects::nonNull).collect(Collectors.toSet());
        evidence.forScopes(ids, suppliers).stream().filter(e -> "FAIL".equals(e.result()))
                .forEach(e -> out.add(failedTest(e)));
        return out;
    }

    private List<Finding> claimFindings(Lot lot, LocalDate asOf) {
        List<Finding> out = new ArrayList<>();
        for (ClaimType type : List.of(ClaimType.RECYCLED, ClaimType.ORGANIC)) {
            Supported s = claims.evaluate(lot, type, asOf);
            String label = type.name().toLowerCase(Locale.ROOT);
            switch (s.status()) {
                case EXCEEDS_CERTIFIED:
                    out.add(new Finding("OVER_CLAIMED_" + type.name(), "HIGH", "LOT", lot.code(), String.format(Locale.ROOT,
                            "Declared %.1f%% %s content but evidence certifies only %.1f%%; the passport shows %.1f%%",
                            s.declaredPct(), label, s.certifiedPct(), s.supportedPct())));
                    break;
                case EXPIRED:
                    out.add(new Finding("EXPIRED_CERTIFICATE", "HIGH", "LOT", lot.code(), String.format(Locale.ROOT,
                            "The %s claim of %.1f%% has no valid certificate on %s; the passport drops the claim",
                            label, s.declaredPct(), asOf)));
                    break;
                case NO_EVIDENCE:
                    out.add(new Finding("UNSUPPORTED_CLAIM", "HIGH", "LOT", lot.code(), String.format(Locale.ROOT,
                            "Declared %.1f%% %s content without any certificate; the passport shows none",
                            s.declaredPct(), label)));
                    break;
                default:
                    break;
            }
        }
        return out;
    }

    private Finding flag(EventFlag f) {
        return new Finding("MASS_BALANCE_VIOLATION", "HIGH", "LOT", f.lotCode(), f.code() + ": " + f.message());
    }

    private Finding orphan(Lot l) {
        return new Finding("ORPHAN_LOT", "HIGH", "LOT", l.code(),
                "Lot was created by step " + l.originStep() + " but has no source lot: its origin is unknown");
    }

    private Finding failedTest(Evidence e) {
        return new Finding("LOT_FAILED_TEST", "HIGH", "EVIDENCE", String.valueOf(e.id()),
                "Test report " + e.typeCode() + " from " + e.issuer() + " failed (scope " + e.scopeType() + " " + e.scopeId() + ")");
    }
}
