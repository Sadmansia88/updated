package com.threadtrace.passport.application;

import com.threadtrace.evidence.domain.EvidenceEvents.CertificateExpired;
import com.threadtrace.evidence.domain.EvidenceEvents.EvidenceChanged;
import com.threadtrace.lot.application.TraceService;
import com.threadtrace.lot.domain.Lot;
import com.threadtrace.lot.domain.LotEventRecorded;
import com.threadtrace.lot.infra.jdbc.LotRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Observer (FR5, FR7): passports follow the events behind them. A shipment publishes its passports; new or expired
 * evidence and corrections recalculate the claims of every passport downstream of the affected lots.
 */
@Component
public class PassportRefreshListener {
    private final PassportService passports;
    private final TraceService trace;
    private final LotRepository lots;
    private final Clock clock;

    public PassportRefreshListener(PassportService passports, TraceService trace, LotRepository lots, Clock clock) {
        this.passports = passports;
        this.trace = trace;
        this.lots = lots;
        this.clock = clock;
    }

    @EventListener
    public void onLotEvent(LotEventRecorded e) {
        LocalDate today = LocalDate.now(clock);
        if (e.shipmentRef() != null) {
            passports.generateForShipment(e.shipmentRef(), today);
        } else if ("CORRECT".equalsIgnoreCase(e.type())) {
            passports.refreshExisting(trace.downstreamShipments(e.lotIds()), today);
        }
    }

    @EventListener
    public void onExpired(CertificateExpired e) {
        refreshScope(e.scopeType(), e.scopeId(), e.asOf());
    }

    @EventListener
    public void onEvidence(EvidenceChanged e) {
        refreshScope(e.scopeType(), e.scopeId(), e.asOf());
    }

    private void refreshScope(String scopeType, long scopeId, LocalDate asOf) {
        List<Long> lotIds = "LOT".equals(scopeType) ? List.of(scopeId)
                : lots.bySupplier(scopeId).stream().map(Lot::id).toList();
        if (lotIds.isEmpty()) {
            return;
        }
        Set<String> shipments = trace.downstreamShipments(lotIds);
        passports.refreshExisting(shipments, asOf);
    }
}
