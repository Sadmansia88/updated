package com.threadtrace.passport.application;

import com.threadtrace.audit.application.Finding;
import com.threadtrace.claims.ContentResult;
import com.threadtrace.evidence.domain.Evidence;
import com.threadtrace.footprint.domain.Footprint;
import com.threadtrace.lot.domain.Lot;
import com.threadtrace.lot.domain.LotModels.LotEvent;
import com.threadtrace.registry.domain.RegistryModels.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Everything the contributors need to write their sections: loaded once, from the lineage of the shipped cartons. */
public record PassportContext(Shipment shipment, Style style, Brand brand, LocalDate asOf, List<ShippedLot> items,
                              Map<Long, Lot> ancestry, List<LotEvent> events, Map<Long, Party> parties,
                              List<Evidence> validEvidence, ContentResult content, Footprint footprintPerPiece,
                              String footprintMethod, double pieces, List<Finding> findings,
                              Map<String, String> heads, String integrityRoot) {

    public record ShippedLot(Lot lot, double quantity, double pieces) {
    }
}
