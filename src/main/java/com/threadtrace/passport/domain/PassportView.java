package com.threadtrace.passport.domain;

import com.threadtrace.shared.Audience;

import java.time.Instant;
import java.util.List;

/**
 * One DTO type per audience (Spring Boot focus: "separate DTO projections per audience").
 * The public type has no field that could carry brand or auditor data.
 */
public sealed interface PassportView permits PublicPassportView, BrandPassportView, AuditorPassportView {
    String passportKey();

    int version();

    Audience audience();

    Instant generatedAt();

    List<SectionView> sections();
}
