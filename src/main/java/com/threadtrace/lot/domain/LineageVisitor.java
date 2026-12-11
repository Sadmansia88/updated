package com.threadtrace.lot.domain;

public interface LineageVisitor<R> {
    R visitSource(SourceLot source);

    R visitDerived(DerivedLot derived);
}
