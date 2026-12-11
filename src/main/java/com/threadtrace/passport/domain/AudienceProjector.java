package com.threadtrace.passport.domain;

import com.threadtrace.shared.Audience;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * FR8: the only place where a passport is narrowed to an audience. A field is copied into a view only if its
 * visibility is at or below the audience, so confidential fields cannot reach the public view by accident.
 */
public final class AudienceProjector {
    private AudienceProjector() {
    }

    public static PassportView project(Passport p, Audience audience, String verifyUrl) {
        List<SectionView> sections = new ArrayList<>();
        for (PassportSection s : p.sections()) {
            Map<String, Object> fields = new LinkedHashMap<>();
            for (PassportField f : s.fields()) {
                if (audience.atLeast(f.visibility())) {
                    fields.put(f.name(), f.value());
                }
            }
            if (!fields.isEmpty()) {
                sections.add(new SectionView(s.key(), s.title(), fields));
            }
        }
        switch (audience) {
            case AUDITOR:
                return new AuditorPassportView(p.key(), p.version(), p.generatedAt(), p.brandCode(),
                        p.integrityRoot(), sections);
            case BRAND:
                return new BrandPassportView(p.key(), p.version(), p.generatedAt(), p.brandCode(), sections);
            default:
                return new PublicPassportView(p.key(), p.version(), p.generatedAt(), sections, verifyUrl);
        }
    }
}
