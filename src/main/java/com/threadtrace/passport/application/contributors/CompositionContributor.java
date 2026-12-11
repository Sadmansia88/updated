package com.threadtrace.passport.application.contributors;

import com.threadtrace.claims.ContentResult;
import com.threadtrace.passport.application.PassportContext;
import com.threadtrace.passport.application.PassportContributor;
import com.threadtrace.passport.domain.PassportSection;
import com.threadtrace.shared.Audience;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Fibre composition and recycled / organic content. Only SUPPORTED content is public: a claim whose evidence has
 * expired or is missing simply is not there (FR5). The declared figures stay in the auditor view for comparison.
 */
@Component
@Order(20)
public class CompositionContributor implements PassportContributor {
    @Override
    public List<PassportSection> contribute(PassportContext c) {
        ContentResult content = c.content();
        Map<String, Double> fibres = new TreeMap<>();
        content.composition().forEach((k, v) -> fibres.put(k, Numbers.round(v * 100, 1)));
        PassportSection.Builder b = PassportSection.builder("composition", "Fibre composition")
                .field("fibresPct", fibres.isEmpty() ? null : fibres, Audience.PUBLIC);
        if (content.recycled() > 1e-9) {
            b.field("recycledContentPct", Numbers.round(content.recycled() * 100, 1), Audience.PUBLIC);
        }
        if (content.organic() > 1e-9) {
            b.field("organicContentPct", Numbers.round(content.organic() * 100, 1), Audience.PUBLIC);
        }
        b.field("declaredRecycledPct", Numbers.round(content.declaredRecycled() * 100, 1), Audience.AUDITOR);
        b.field("declaredOrganicPct", Numbers.round(content.declaredOrganic() * 100, 1), Audience.AUDITOR);
        return List.of(b.build());
    }
}
