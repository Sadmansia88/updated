package com.threadtrace.lot.domain;

/** State pattern: what a lot may do depends on the state it is in. Violations throw a rule exception. */
public interface LotState {
    void checkCanConsume(String lotCode);

    void checkCanShip(String lotCode);

    LotStatus afterConsumption(double remaining);

    LotStatus afterShipment(double remaining);

    LotStatus onQuarantine();
}
