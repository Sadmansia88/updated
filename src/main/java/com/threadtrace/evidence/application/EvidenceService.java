package com.threadtrace.evidence.application;

import com.threadtrace.config.TtProperties;
import com.threadtrace.evidence.domain.Alert;
import com.threadtrace.evidence.domain.Evidence;
import com.threadtrace.evidence.domain.EvidenceEvents.EvidenceChanged;
import com.threadtrace.evidence.infra.jdbc.EvidenceRepository;
import com.threadtrace.lot.application.LotLifecycleService;
import com.threadtrace.lot.domain.Lot;
import com.threadtrace.lot.infra.jdbc.LotRepository;
import com.threadtrace.registry.domain.RegistryModels.Party;
import com.threadtrace.registry.infra.jdbc.RegistryRepository;
import com.threadtrace.shared.ClaimType;
import com.threadtrace.shared.NotFoundException;
import com.threadtrace.shared.RuleViolationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/** FR5: attach certificates and test reports to suppliers or lots. */
@Service
@Transactional
public class EvidenceService {

    /** scopeType: SUPPLIER or LOT; scopeCode: the supplier's or the lot's code. */
    public record AttachEvidence(String typeCode, String issuer, String scopeType, String scopeCode,
                                 LocalDate validFrom, LocalDate validTo, Double certifiedRecycledPct,
                                 Double certifiedOrganicPct, String result) {
    }

    private final TtProperties props;
    private final EvidenceRepository repo;
    private final RegistryRepository registry;
    private final LotRepository lots;
    private final LotLifecycleService lifecycle;
    private final EvidenceStorage storage;
    private final ApplicationEventPublisher publisher;
    private final Clock clock;

    public EvidenceService(TtProperties props, EvidenceRepository repo, RegistryRepository registry,
                           LotRepository lots, LotLifecycleService lifecycle, EvidenceStorage storage,
                           ApplicationEventPublisher publisher, Clock clock) {
        this.props = props;
        this.repo = repo;
        this.registry = registry;
        this.lots = lots;
        this.lifecycle = lifecycle;
        this.storage = storage;
        this.publisher = publisher;
        this.clock = clock;
    }

    public Evidence attach(AttachEvidence cmd, String fileName, InputStream file) {
        if (cmd.typeCode() == null || !props.evidenceTypes().containsKey(cmd.typeCode())) {
            throw new RuleViolationException("UNKNOWN_EVIDENCE_TYPE", "Evidence type '" + cmd.typeCode()
                    + "' is not configured");
        }
        if (cmd.validFrom() == null || cmd.validTo() == null || cmd.validTo().isBefore(cmd.validFrom())) {
            throw new RuleViolationException("INVALID_VALIDITY", "validFrom and validTo are required, validTo >= validFrom");
        }
        if (cmd.issuer() == null || cmd.issuer().isBlank()) {
            throw new IllegalArgumentException("issuer is required");
        }
        ClaimType claim = props.claimOf(cmd.typeCode());
        String result = cmd.result();
        if (claim == ClaimType.TEST) {
            if (!"PASS".equals(result) && !"FAIL".equals(result)) {
                throw new RuleViolationException("INVALID_RESULT", "A test report needs result PASS or FAIL");
            }
        } else {
            result = null;
        }
        String scope = cmd.scopeType() == null ? "" : cmd.scopeType().toUpperCase();
        long scopeId;
        if ("SUPPLIER".equals(scope)) {
            Party p = registry.partyByCode(cmd.scopeCode())
                    .orElseThrow(() -> new NotFoundException("Unknown supplier " + cmd.scopeCode()));
            scopeId = p.id();
        } else if ("LOT".equals(scope)) {
            Lot l = lots.byCode(cmd.scopeCode()).orElseThrow(() -> new NotFoundException("Unknown lot " + cmd.scopeCode()));
            scopeId = l.id();
        } else {
            throw new RuleViolationException("INVALID_SCOPE", "scopeType must be SUPPLIER or LOT");
        }
        String key = null;
        if (file != null) {
            try {
                key = storage.store(fileName, file);
            } catch (IOException e) {
                throw new IllegalStateException("Cannot store evidence file", e);
            }
        }
        Evidence ev = new Evidence(0, cmd.typeCode(), fileName, key, cmd.issuer(), scope, scopeId, cmd.validFrom(),
                cmd.validTo(), cmd.certifiedRecycledPct(), cmd.certifiedOrganicPct(), result,
                clock.millis());
        long id = repo.insert(ev);
        if (claim == ClaimType.TEST && "FAIL".equals(result) && "LOT".equals(scope)) {
            lifecycle.quarantine(scopeId);
        }
        publisher.publishEvent(new EvidenceChanged(id, scope, scopeId, LocalDate.now(clock)));
        return repo.byId(id).orElseThrow();
    }

    public List<Evidence> forScope(String scopeType, String scopeCode) {
        String scope = scopeType.toUpperCase();
        if ("SUPPLIER".equals(scope)) {
            return repo.forScope(scope, registry.partyByCode(scopeCode)
                    .orElseThrow(() -> new NotFoundException("Unknown supplier " + scopeCode)).id());
        }
        return repo.forScope("LOT", lots.byCode(scopeCode)
                .orElseThrow(() -> new NotFoundException("Unknown lot " + scopeCode)).id());
    }

    public Evidence get(long id) {
        return repo.byId(id).orElseThrow(() -> new NotFoundException("Evidence " + id + " not found"));
    }

    public InputStream openFile(long id) {
        Evidence e = get(id);
        if (e.storageKey() == null) {
            throw new NotFoundException("Evidence " + id + " has no file");
        }
        try {
            return storage.open(e.storageKey());
        } catch (IOException ex) {
            throw new NotFoundException("Evidence file is not available");
        }
    }

    public List<Alert> alerts() {
        return repo.alerts();
    }

    public List<Evidence> expiringWithin(int days) {
        LocalDate today = LocalDate.now(clock);
        return repo.endingBetween(today, today.plusDays(days));
    }
}
