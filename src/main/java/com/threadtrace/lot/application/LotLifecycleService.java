package com.threadtrace.lot.application;

import com.threadtrace.lot.domain.Lot;
import com.threadtrace.lot.domain.LotStatus;
import com.threadtrace.lot.infra.jdbc.LotRepository;
import com.threadtrace.shared.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** State transitions that come from outside the event log, such as a failed laboratory test. */
@Service
@Transactional
public class LotLifecycleService {
    private final LotRepository lots;

    public LotLifecycleService(LotRepository lots) {
        this.lots = lots;
    }

    /** Moves an ACTIVE lot to QUARANTINED; lots already consumed or shipped keep their status (State pattern). */
    public LotStatus quarantine(long lotId) {
        Lot lot = lots.byId(lotId).orElseThrow(() -> new NotFoundException("Unknown lot id " + lotId));
        LotStatus next = lot.state().onQuarantine();
        if (next != lot.status()) {
            lots.updateProjection(lot.id(), lot.remaining(), next);
        }
        return next;
    }
}
