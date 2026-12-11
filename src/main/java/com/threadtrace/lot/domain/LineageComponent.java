package com.threadtrace.lot.domain;

/**
 * Composite pattern: a lot's lineage is a tree (really a DAG) of lots. A {@link SourceLot} is a leaf
 * (received from a supplier); a {@link DerivedLot} is a composite made from parent lots.
 * Roll-ups (footprint, claims) are Visitors over this structure.
 */
public sealed interface LineageComponent permits SourceLot, DerivedLot {
    Lot lot();

    <R> R accept(LineageVisitor<R> visitor);
}
