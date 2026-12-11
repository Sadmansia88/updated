package com.threadtrace.passport.domain;

import com.threadtrace.shared.Audience;

import java.time.Instant;
import java.util.List;

public record BrandPassportView(String passportKey, int version, Instant generatedAt, String brandCode,
                                List<SectionView> sections) implements PassportView {
    @Override
    public Audience audience() {
        return Audience.BRAND;
    }
}
