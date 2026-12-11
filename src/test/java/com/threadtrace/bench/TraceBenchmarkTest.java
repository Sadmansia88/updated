package com.threadtrace.bench;

import com.threadtrace.IntegrationSupport;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import com.threadtrace.lot.application.TraceService;
import com.threadtrace.shared.Audience;
import com.threadtrace.shared.Caller;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;

import static com.threadtrace.IntegrationSupport.H2_OPTIONS;
import static com.threadtrace.IntegrationSupport.URL;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * QA1: a backward and a forward trace across 6 process levels on about 200,000 lots and 2,000,000 events must return
 * in under 2 seconds. Run on demand: {@code mvn test -Pbench}. The printed BENCH line feeds ADR-002.
 * Events are inserted with placeholder hashes: this test measures lineage queries, not integrity.
 */
@Tag("bench")
@SpringBootTest(properties = {URL + "bench" + H2_OPTIONS})
class TraceBenchmarkTest {
    @DynamicPropertySource
    static void dirs(DynamicPropertyRegistry registry) {
        IntegrationSupport.freshDirs(registry, "bench");
    }

    private static final int LEVELS = 6;
    private static final int CHAINS = 33_333;                 // 33,333 chains x 6 lots = 199,998 lots
    private static final int EVENTS_PER_LOT = 10;
    private static final int BATCH = 20_000;

    @Autowired JdbcTemplate jdbc;
    @Autowired TraceService trace;

    @Test
    void backwardAndForwardTraceStayUnderTwoSeconds() {
        long lots = load();
        Caller auditor = new Caller(Audience.AUDITOR, null, false, "bench");
        String carton = "L" + lots;   // last lot of the last chain: level 6
        String fabric = "L1";         // first lot of the first chain: level 1

        trace.backward(carton, auditor);               // warm-up
        trace.forward(fabric, auditor);

        long t0 = System.nanoTime();
        int back = trace.backward(carton, auditor).nodes().size();
        long backMs = (System.nanoTime() - t0) / 1_000_000;
        t0 = System.nanoTime();
        int fwd = trace.forward(fabric, auditor).nodes().size();
        long fwdMs = (System.nanoTime() - t0) / 1_000_000;

        System.out.printf("BENCH lots=%d events=%d backward=%d ms (%d nodes) forward=%d ms (%d nodes)%n",
                lots, lots * EVENTS_PER_LOT, backMs, back, fwdMs, fwd);
        assertTrue(back >= LEVELS && fwd >= LEVELS);
        assertTrue(backMs < 2000, "backward trace took " + backMs + " ms");
        assertTrue(fwdMs < 2000, "forward trace took " + fwdMs + " ms");
    }

    /** Inserts chains of 6 lots (receive, cut, sew, wash, finish, pack) with explicit ids; returns the lot count. */
    private long load() {
        String[] steps = {"RECEIVE", "CUT", "SEW", "WASH", "FINISH", "PACK"};
        List<Object[]> lotRows = new ArrayList<>();
        List<Object[]> edgeRows = new ArrayList<>();
        List<Object[]> eventRows = new ArrayList<>();
        long lotId = 0;
        long edgeId = 0;
        long eventId = 0;
        for (int c = 0; c < CHAINS; c++) {
            for (int level = 0; level < LEVELS; level++) {
                lotId++;
                lotRows.add(new Object[]{lotId, "L" + lotId, level == 0 ? "FABRIC" : "GARMENT", "KG", 1.0, 0.0, 100.0,
                        100.0, "ACTIVE", steps[level], "{}"});
                if (level > 0) {
                    edgeId++;
                    edgeRows.add(new Object[]{edgeId, eventId + 1, lotId, lotId - 1, 100.0, 100.0, 0.0});
                }
                for (int s = 1; s <= EVENTS_PER_LOT; s++) {
                    eventId++;
                    eventRows.add(new Object[]{eventId, lotId, s, steps[level], 1_700_000_000_000L + s, 100.0, "KG",
                            "0".repeat(64), "1".repeat(64)});
                }
            }
            if (lotRows.size() >= BATCH || c == CHAINS - 1) {
                flush(lotRows, edgeRows, eventRows);
            }
        }
        return lotId;
    }

    private void flush(List<Object[]> lotRows, List<Object[]> edgeRows, List<Object[]> eventRows) {
        jdbc.batchUpdate("INSERT INTO lot(id, code, kind, unit, unit_mass_kg, pieces_per_unit, initial_quantity, remaining,"
                + " status, origin_step, attributes) VALUES (?,?,?,?,?,?,?,?,?,?,?)", lotRows);
        jdbc.batchUpdate("INSERT INTO lot_edge(id, event_id, child_lot_id, parent_lot_id, quantity, mass_kg, pieces)"
                + " VALUES (?,?,?,?,?,?,?)", edgeRows);
        jdbc.batchUpdate("INSERT INTO lot_event(id, lot_id, seq, type, occurred_ms, quantity, unit, prev_hash, hash)"
                + " VALUES (?,?,?,?,?,?,?,?,?)", eventRows);
        lotRows.clear();
        edgeRows.clear();
        eventRows.clear();
    }
}
