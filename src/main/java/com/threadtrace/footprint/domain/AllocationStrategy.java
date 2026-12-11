package com.threadtrace.footprint.domain;

/**
 * Strategy pattern (FR6): how footprint is shared when a lot splits into several lots or several lots merge.
 * The weight of an edge, divided by the sum of weights of all edges of the same parent, is its share.
 */
public interface AllocationStrategy {
    String name();

    double weight(double massKg, double pieces);
}
