package com.threadtrace.evidence.domain;

import java.time.LocalDate;

/**
 * FR5: a certificate or test report (file, type, issuer, scope, validity dates). Scope is a supplier or a lot.
 * For test reports {@code result} is PASS or FAIL.
 */
public record Evidence(long id, String typeCode, String fileName, String storageKey, String issuer,
                       String scopeType, long scopeId, LocalDate validFrom, LocalDate validTo,
                       Double certifiedRecycledPct, Double certifiedOrganicPct, String result, long createdMs) {

    public boolean validAt(LocalDate date) {
        return !date.isBefore(validFrom) && !date.isAfter(validTo);
    }
}
