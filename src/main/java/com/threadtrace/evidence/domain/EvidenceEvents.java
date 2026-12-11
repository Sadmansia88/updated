package com.threadtrace.evidence.domain;

import java.time.LocalDate;

/** Application events (Observer pattern) published by the evidence module. */
public final class EvidenceEvents {
    private EvidenceEvents() {
    }

    /** Evidence was attached: claims that depend on its scope may change. */
    public record EvidenceChanged(long evidenceId, String scopeType, long scopeId, LocalDate asOf) {
    }

    /** A certificate will expire within the alert window (default 30 days). */
    public record CertificateExpiring(long evidenceId, LocalDate validTo, LocalDate asOf) {
    }

    /** A certificate is no longer valid: every claim that depended on it must be recalculated. */
    public record CertificateExpired(long evidenceId, String scopeType, long scopeId, LocalDate asOf) {
    }
}
