package com.threadtrace.passport.domain;

import java.time.Instant;
import java.util.List;

/**
 * FR7: the complete passport of one style in one shipment, for ALL audiences. Fields carry their own visibility;
 * the audience views are projections of this (see {@link AudienceProjector}). Versions are immutable.
 */
public record Passport(String key, int version, String shipmentRef, String styleCode, String brandCode,
                       Instant generatedAt, String integrityRoot, List<PassportSection> sections) {
}
