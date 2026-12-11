package com.threadtrace.passport.application.contributors;

import com.threadtrace.audit.application.Finding;
import com.threadtrace.passport.application.PassportContext;
import com.threadtrace.passport.application.PassportContributor;
import com.threadtrace.passport.domain.PassportSection;
import com.threadtrace.shared.Audience;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Auditor-only evidence trail: integrity root, lots covered and every finding behind this passport. */
@Component
@Order(90)
public class IntegrityContributor implements PassportContributor {
    @Override
    public List<PassportSection> contribute(PassportContext c) {
        List<String> findings = new ArrayList<>();
        for (Finding f : c.findings()) {
            findings.add(f.code() + " [" + f.subject() + "]: " + f.message());
        }
        return List.of(PassportSection.builder("integrity", "Integrity and findings")
                .field("integrityRoot", c.integrityRoot(), Audience.AUDITOR)
                .field("lotCount", c.heads().size(), Audience.AUDITOR)
                .field("lots", new ArrayList<>(c.heads().keySet()), Audience.AUDITOR)
                .field("findings", findings.isEmpty() ? null : findings, Audience.AUDITOR)
                .build());
    }
}
