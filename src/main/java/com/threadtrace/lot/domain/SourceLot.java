package com.threadtrace.lot.domain;

public record SourceLot(Lot lot) implements LineageComponent {
    @Override
    public <R> R accept(LineageVisitor<R> visitor) {
        return visitor.visitSource(this);
    }
}
