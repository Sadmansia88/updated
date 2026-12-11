package com.threadtrace.passport.domain;

import com.threadtrace.shared.Audience;

import java.time.Instant;
import java.util.List;

public record PublicPassportView(String passportKey, int version, Instant generatedAt, List<SectionView> sections,
                                 String verifyUrl) implements PassportView {
    @Override
    public Audience audience() {
        return Audience.PUBLIC;
    }
}
