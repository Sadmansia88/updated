package com.threadtrace.passport.domain;

import com.threadtrace.shared.Audience;

import java.time.Instant;
import java.util.List;

public record AuditorPassportView(String passportKey, int version, Instant generatedAt, String brandCode,
                                  String integrityRoot, List<SectionView> sections) implements PassportView {
    @Override
    public Audience audience() {
        return Audience.AUDITOR;
    }
}
