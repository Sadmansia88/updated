package com.threadtrace.lot.domain;

import com.threadtrace.lot.domain.LotModels.Edge;

/**
 * One parent contribution to a derived lot. The parent totals are the sums over ALL of the parent's outgoing
 * edges, so allocation shares always add up to 100% of the parent.
 */
public record LineageLink(LineageComponent parent, Edge edge, double parentTotalMassKg, double parentTotalPieces) {
}
