package com.threadtrace.lot.domain;

/** Lifecycle of a lot. Behaviour lives in the State objects (State pattern), see {@link LotState}. */
public enum LotStatus {
    ACTIVE, CONSUMED, SHIPPED, QUARANTINED;

    public LotState state() {
        switch (this) {
            case ACTIVE:
                return LotStates.ACTIVE;
            case CONSUMED:
                return LotStates.CONSUMED;
            case SHIPPED:
                return LotStates.SHIPPED;
            default:
                return LotStates.QUARANTINED;
        }
    }
}
