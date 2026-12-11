package com.threadtrace.claims;

import com.threadtrace.config.TtProperties;
import com.threadtrace.evidence.domain.Evidence;
import com.threadtrace.evidence.infra.jdbc.EvidenceRepository;
import com.threadtrace.lot.domain.Lot;
import com.threadtrace.shared.ClaimType;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * FR4 / FR5: decides how much of a declared recycled or organic claim the evidence supports on a given date.
 * A claim is supported only by a valid certificate of the matching type, and never beyond the certified percentage.
 */
@Component
public class ClaimEvaluator {

    public enum Status { NONE_DECLARED, NO_EVIDENCE, EXPIRED, EXCEEDS_CERTIFIED, OK }

    /** Percentages are 0..100. supportedPct is what may be published. */
    public record Supported(ClaimType claim, double declaredPct, double certifiedPct, double supportedPct,
                            Status status, List<Long> evidenceIds) {
        public double supportedFraction() {
            return supportedPct / 100.0;
        }

        public double declaredFraction() {
            return declaredPct / 100.0;
        }
    }

    public static String attributeOf(ClaimType claim) {
        return claim == ClaimType.RECYCLED ? "declaredRecycledPct" : "declaredOrganicPct";
    }

    private final TtProperties props;
    private final EvidenceRepository evidence;

    public ClaimEvaluator(TtProperties props, EvidenceRepository evidence) {
        this.props = props;
        this.evidence = evidence;
    }

    public Supported evaluate(Lot lot, ClaimType claim, LocalDate asOf) {
        double declared = lot.attribute(attributeOf(claim));
        if (declared <= 0) {
            return new Supported(claim, 0, 0, 0, Status.NONE_DECLARED, List.of());
        }
        List<Evidence> all = evidence.forLotOrSupplier(lot.id(), lot.supplierId()).stream()
                .filter(e -> props.claimOf(e.typeCode()) == claim).toList();
        if (all.isEmpty()) {
            return new Supported(claim, declared, 0, 0, Status.NO_EVIDENCE, List.of());
        }
        List<Evidence> valid = all.stream().filter(e -> e.validAt(asOf)).toList();
        if (valid.isEmpty()) {
            return new Supported(claim, declared, 0, 0, Status.EXPIRED, all.stream().map(Evidence::id).toList());
        }
        double certified = valid.stream().mapToDouble(e -> certifiedPct(e, claim)).max().orElse(0);
        double supported = Math.min(declared, certified);
        Status status = declared > certified + 1e-9 ? Status.EXCEEDS_CERTIFIED : Status.OK;
        return new Supported(claim, declared, certified, supported, status, valid.stream().map(Evidence::id).toList());
    }

    private static double certifiedPct(Evidence e, ClaimType claim) {
        Double pct = claim == ClaimType.RECYCLED ? e.certifiedRecycledPct() : e.certifiedOrganicPct();
        return pct == null ? 100.0 : pct;
    }
}
