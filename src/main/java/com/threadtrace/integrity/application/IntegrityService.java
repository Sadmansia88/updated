package com.threadtrace.integrity.application;

import com.threadtrace.lot.domain.HashChain;
import com.threadtrace.lot.domain.Lot;
import com.threadtrace.lot.domain.LotModels.LotEvent;
import com.threadtrace.lot.infra.jdbc.EventRepository;
import com.threadtrace.lot.infra.jdbc.LotRepository;
import com.threadtrace.shared.Hashing;
import com.threadtrace.shared.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/** FR10: recomputes the hash chains and proves that the events behind a lot (or a passport) are unaltered. */
@Service
@Transactional(readOnly = true)
public class IntegrityService {

    public record LotVerification(String lot, boolean valid, int events, String headHash, List<String> problems) {
    }

    private final LotRepository lots;
    private final EventRepository events;

    public IntegrityService(LotRepository lots, EventRepository events) {
        this.lots = lots;
        this.events = events;
    }

    public LotVerification verifyLot(String code) {
        Lot lot = lots.byCode(code).orElseThrow(() -> new NotFoundException("Lot " + code + " not found"));
        return verifyLot(lot);
    }

    public LotVerification verifyLot(Lot lot) {
        List<String> problems = new ArrayList<>();
        List<LotEvent> chain = events.byLot(lot.id());
        String prev = HashChain.GENESIS;
        int expectedSeq = 1;
        for (LotEvent e : chain) {
            if (e.seq() != expectedSeq) {
                problems.add("event " + e.id() + ": expected sequence " + expectedSeq + " but found " + e.seq());
            }
            expectedSeq = e.seq() + 1;
            if (!e.prevHash().equals(prev)) {
                problems.add("event " + e.id() + ": previous hash does not match the chain");
            }
            String recomputed = HashChain.hash(e.prevHash(), lot.code(), e.seq(), e.type(),
                    e.occurredAt().toEpochMilli(), e.quantity(), e.unit(), e.inputs(), e.payload());
            if (!recomputed.equals(e.hash())) {
                problems.add("event " + e.id() + ": content was altered (hash mismatch)");
            }
            prev = e.hash();
            problems.addAll(verifyInputLinks(e));
        }
        return new LotVerification(lot.code(), problems.isEmpty(), chain.size(), prev, problems);
    }

    /** Each input recorded in an event names the head hash of the parent's chain at that moment; it must still exist. */
    private List<String> verifyInputLinks(LotEvent e) {
        List<String> problems = new ArrayList<>();
        if (e.inputs() == null || e.inputs().isBlank()) {
            return problems;
        }
        for (String part : e.inputs().split(";")) {
            String[] f = part.split(":");
            if (f.length != 3) {
                problems.add("event " + e.id() + ": malformed input record");
                continue;
            }
            Optional<Lot> parent = lots.byCode(f[0]);
            if (parent.isEmpty()) {
                problems.add("event " + e.id() + ": input lot " + f[0] + " no longer exists");
                continue;
            }
            Set<String> hashes = events.byLot(parent.get().id()).stream().map(LotEvent::hash).collect(Collectors.toSet());
            if (!f[2].equals(HashChain.GENESIS) && !hashes.contains(f[2])) {
                problems.add("event " + e.id() + ": input lot " + f[0] + " no longer matches the recorded chain");
            }
        }
        return problems;
    }

    /** True when the given hash is a point on the lot's chain (a published head must still be on it). */
    public boolean chainContains(Lot lot, String hash) {
        if (HashChain.GENESIS.equals(hash)) {
            return true;
        }
        return events.byLot(lot.id()).stream().anyMatch(e -> e.hash().equals(hash));
    }

    /** Head hash of every lot's chain. */
    public Map<String, String> heads(Collection<Lot> lotsToHash) {
        Map<String, String> out = new TreeMap<>();
        for (Lot l : lotsToHash) {
            out.put(l.code(), events.headHash(l.id()));
        }
        return out;
    }

    /** One hash over the heads of all given lots: it changes if any event behind them changes or is added. */
    public String rootHash(Map<String, String> heads) {
        return Hashing.sha256(new TreeMap<>(heads).entrySet().stream()
                .map(e -> e.getKey() + "=" + e.getValue()).collect(Collectors.joining("\n")));
    }

    public List<Lot> lotsByCodes(Collection<String> codes) {
        List<Lot> out = new ArrayList<>();
        for (String c : codes) {
            lots.byCode(c).ifPresent(out::add);
        }
        return out;
    }
}
