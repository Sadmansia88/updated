package com.threadtrace.lot.domain;

import java.time.Instant;

public final class LotModels {
    private LotModels() {
    }

    /** An immutable event on one lot's hash chain (FR2, FR10). Corrections are new events. */
    public record LotEvent(long id, long lotId, int seq, String type, Instant occurredAt, double quantity,
                           String unit, Long facilityId, Long lineId, String recordedBy, String groupRef,
                           String payload, String inputs, String prevHash, String hash, Long correctsEventId) {
    }

    /** Parent -> child link of the lineage graph. depth is relative to the traced lot (1 = direct). */
    public record Edge(long id, long eventId, long childLotId, long parentLotId, double quantity, double massKg,
                       double pieces, int depth) {
    }

    public record ShipmentItem(Lot lot, double quantity) {
    }

    public record ShipmentLink(long lotId, String shipmentRef, String buyerName, String destinationCountry) {
    }

    public record EventFlag(long eventId, String lotCode, String code, String message) {
    }
}
