package com.threadtrace.lot.domain;

import com.threadtrace.shared.RuleViolationException;

/** The four concrete states of a lot. */
final class LotStates {
    static final double EPS = 1e-9;

    private LotStates() {
    }

    private abstract static class Closed implements LotState {
        private final String code;
        private final String why;

        Closed(String code, String why) {
            this.code = code;
            this.why = why;
        }

        @Override
        public void checkCanConsume(String lotCode) {
            throw new RuleViolationException(code, "Lot " + lotCode + " " + why + " and cannot be used as input");
        }

        @Override
        public void checkCanShip(String lotCode) {
            throw new RuleViolationException(code, "Lot " + lotCode + " " + why + " and cannot be shipped");
        }
    }

    static final LotState ACTIVE = new LotState() {
        @Override
        public void checkCanConsume(String lotCode) {
        }

        @Override
        public void checkCanShip(String lotCode) {
        }

        @Override
        public LotStatus afterConsumption(double remaining) {
            return remaining <= EPS ? LotStatus.CONSUMED : LotStatus.ACTIVE;
        }

        @Override
        public LotStatus afterShipment(double remaining) {
            return remaining <= EPS ? LotStatus.SHIPPED : LotStatus.ACTIVE;
        }

        @Override
        public LotStatus onQuarantine() {
            return LotStatus.QUARANTINED;
        }
    };

    static final LotState CONSUMED = new Closed("LOT_CONSUMED", "is fully consumed") {
        @Override
        public LotStatus afterConsumption(double remaining) {
            return LotStatus.CONSUMED;
        }

        @Override
        public LotStatus afterShipment(double remaining) {
            return LotStatus.CONSUMED;
        }

        @Override
        public LotStatus onQuarantine() {
            return LotStatus.CONSUMED; // already used: the failed test becomes a finding instead
        }
    };

    static final LotState SHIPPED = new Closed("LOT_SHIPPED", "is fully shipped") {
        @Override
        public LotStatus afterConsumption(double remaining) {
            return LotStatus.SHIPPED;
        }

        @Override
        public LotStatus afterShipment(double remaining) {
            return LotStatus.SHIPPED;
        }

        @Override
        public LotStatus onQuarantine() {
            return LotStatus.SHIPPED;
        }
    };

    static final LotState QUARANTINED = new Closed("LOT_QUARANTINED", "is quarantined after a failed test") {
        @Override
        public LotStatus afterConsumption(double remaining) {
            return LotStatus.QUARANTINED;
        }

        @Override
        public LotStatus afterShipment(double remaining) {
            return LotStatus.QUARANTINED;
        }

        @Override
        public LotStatus onQuarantine() {
            return LotStatus.QUARANTINED;
        }
    };
}
