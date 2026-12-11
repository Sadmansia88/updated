package com.threadtrace.passport.application.contributors;

import com.threadtrace.passport.application.PassportContext;
import com.threadtrace.passport.application.PassportContributor;
import com.threadtrace.passport.domain.PassportSection;
import com.threadtrace.shared.Audience;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Order(50)
public class CareContributor implements PassportContributor {
    @Override
    public List<PassportSection> contribute(PassportContext c) {
        return List.of(PassportSection.builder("care", "Care, repair and end of life")
                .field("care", c.style().care(), Audience.PUBLIC)
                .field("repair", c.style().repair(), Audience.PUBLIC)
                .field("endOfLife", c.style().endOfLife(), Audience.PUBLIC)
                .build());
    }
}
