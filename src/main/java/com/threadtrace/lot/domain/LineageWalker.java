package com.threadtrace.lot.domain;

import java.util.LinkedHashMap;
import java.util.Map;

/** Collects every distinct lot in a lineage. */
public final class LineageWalker {
    private LineageWalker() {
    }

    public static Map<Long, Lot> collect(LineageComponent root) {
        Map<Long, Lot> out = new LinkedHashMap<>();
        walk(root, out);
        return out;
    }

    public static void walk(LineageComponent node, Map<Long, Lot> out) {
        if (out.putIfAbsent(node.lot().id(), node.lot()) != null) {
            return;
        }
        if (node instanceof DerivedLot) {
            for (LineageLink link : ((DerivedLot) node).links()) {
                walk(link.parent(), out);
            }
        }
    }
}
