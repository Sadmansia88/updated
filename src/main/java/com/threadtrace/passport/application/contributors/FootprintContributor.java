package com.threadtrace.passport.application.contributors;

import com.threadtrace.footprint.domain.Footprint;
import com.threadtrace.passport.application.PassportContext;
import com.threadtrace.passport.application.PassportContributor;
import com.threadtrace.passport.domain.PassportSection;
import com.threadtrace.shared.Audience;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Order(60)
public class FootprintContributor implements PassportContributor {
    @Override
    public List<PassportSection> contribute(PassportContext c) {
        Footprint f = c.footprintPerPiece();
        return List.of(PassportSection.builder("footprint", "Environmental footprint per piece")
                .field("waterLitres", Numbers.round(f.waterLitres(), 2), Audience.PUBLIC)
                .field("energyKwh", Numbers.round(f.energyKwh(), 3), Audience.PUBLIC)
                .field("co2eKg", Numbers.round(f.co2eKg(), 3), Audience.PUBLIC)
                .field("allocationMethod", c.footprintMethod(), Audience.BRAND)
                .build());
    }
}
