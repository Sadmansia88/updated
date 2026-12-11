package com.threadtrace.passport.application.contributors;

import com.threadtrace.passport.application.PassportContext;
import com.threadtrace.passport.application.PassportContributor;
import com.threadtrace.passport.domain.PassportSection;
import com.threadtrace.shared.Audience;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Order(10)
public class ProductContributor implements PassportContributor {
    @Override
    public List<PassportSection> contribute(PassportContext c) {
        return List.of(PassportSection.builder("product", "Product")
                .field("brand", c.brand().name(), Audience.PUBLIC)
                .field("style", c.style().name(), Audience.PUBLIC)
                .field("styleCode", c.style().code(), Audience.PUBLIC)
                .field("pieces", Numbers.round(c.pieces(), 0), Audience.PUBLIC)
                .field("destinationCountry", c.shipment().destinationCountry(), Audience.PUBLIC)
                .field("shippedOn", c.shipment().shippedOn() == null ? null : c.shipment().shippedOn().toString(),
                        Audience.PUBLIC)
                .field("shipment", c.shipment().ref(), Audience.BRAND)
                .field("buyer", c.shipment().buyerName(), Audience.BRAND)
                .build());
    }
}
