package com.threadtrace.lot.application;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Commands of the write side (CQRS): the single shape every lot event is recorded with (FR2). */
public final class LotCommands {
    private LotCommands() {
    }

    public record InputRef(String lotCode, double quantity) {
    }

    public record OutputSpec(String lotCode, String kind, String unit, double quantity, Double unitMassKg,
                             Double piecesPerUnit, String styleCode, Map<String, Object> attributes) {
    }

    public record ProcessData(Double waterLitres, Double energyKwh, String energyFactor, Double materialKg,
                              String materialFactor) {
    }

    /**
     * @param type          a step key from configuration (receive, cut, sew, ..., ship, correct)
     * @param supplierCode  RECEIVE only
     * @param brandCode     RECEIVE only: the brand the goods are bought for
     * @param shipmentRef   SHIP only
     * @param correctsEventId / correctedQuantity  CORRECTION only
     */
    public record RecordEvent(String type, Instant occurredAt, String facilityCode, String lineCode,
                              String supplierCode, String brandCode, String shipmentRef, List<InputRef> inputs,
                              List<OutputSpec> outputs, ProcessData process, Long correctsEventId,
                              Double correctedQuantity, String note) {
        public List<InputRef> inputsOrEmpty() {
            return inputs == null ? List.of() : inputs;
        }

        public List<OutputSpec> outputsOrEmpty() {
            return outputs == null ? List.of() : outputs;
        }
    }

    public record Flag(String code, String message) {
    }

    public record RecordedEvent(String type, String groupRef, List<String> lotCodes, List<Flag> flags) {
    }
}
