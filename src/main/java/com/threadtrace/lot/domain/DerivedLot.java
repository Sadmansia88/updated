package com.threadtrace.lot.domain;

import java.util.List;

public record DerivedLot(Lot lot, List<LineageLink> links) implements LineageComponent {
    @Override
    public <R> R accept(LineageVisitor<R> visitor) {
        return visitor.visitDerived(this);
    }
}
