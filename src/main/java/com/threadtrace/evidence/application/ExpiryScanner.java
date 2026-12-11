package com.threadtrace.evidence.application;

import com.threadtrace.config.TtProperties;
import com.threadtrace.evidence.domain.Evidence;
import com.threadtrace.evidence.domain.EvidenceEvents.CertificateExpired;
import com.threadtrace.evidence.domain.EvidenceEvents.CertificateExpiring;
import com.threadtrace.evidence.infra.jdbc.EvidenceRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * FR5: certificates expiring within 30 days raise an alert; expired ones trigger claim recalculation.
 * Each alert is raised once per certificate. Listeners (passport refresh) react to the published events.
 */
@Service
public class ExpiryScanner {
    public record ScanResult(LocalDate asOf, List<Long> newlyExpiring, List<Long> newlyExpired) {
    }

    private final TtProperties props;
    private final EvidenceRepository repo;
    private final ApplicationEventPublisher publisher;
    private final Clock clock;

    public ExpiryScanner(TtProperties props, EvidenceRepository repo, ApplicationEventPublisher publisher, Clock clock) {
        this.props = props;
        this.repo = repo;
        this.publisher = publisher;
        this.clock = clock;
    }

    @Scheduled(cron = "0 0 2 * * *")
    public void daily() {
        scan(LocalDate.now(clock));
    }

    @Transactional
    public ScanResult scan(LocalDate asOf) {
        List<Long> expiring = new ArrayList<>();
        List<Long> expired = new ArrayList<>();
        long now = clock.millis();
        for (Evidence e : repo.endedBefore(asOf)) {
            String msg = "Certificate " + e.typeCode() + " from " + e.issuer() + " expired on " + e.validTo();
            if (repo.insertAlertIfAbsent("EXPIRED", e.id(), msg, now)) {
                expired.add(e.id());
                publisher.publishEvent(new CertificateExpired(e.id(), e.scopeType(), e.scopeId(), asOf));
            }
        }
        for (Evidence e : repo.endingBetween(asOf, asOf.plusDays(props.expiryAlertDays()))) {
            String msg = "Certificate " + e.typeCode() + " from " + e.issuer() + " expires on " + e.validTo();
            if (repo.insertAlertIfAbsent("EXPIRING", e.id(), msg, now)) {
                expiring.add(e.id());
                publisher.publishEvent(new CertificateExpiring(e.id(), e.validTo(), asOf));
            }
        }
        return new ScanResult(asOf, expiring, expired);
    }
}
