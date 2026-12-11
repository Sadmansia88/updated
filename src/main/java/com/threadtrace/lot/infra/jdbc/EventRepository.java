package com.threadtrace.lot.infra.jdbc;

import com.threadtrace.lot.domain.HashChain;
import com.threadtrace.lot.domain.LotModels.EventFlag;
import com.threadtrace.lot.domain.LotModels.LotEvent;
import com.threadtrace.shared.Db;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Collection;
import java.util.List;

import static com.threadtrace.shared.Db.p;

/** Append-only access to the event log: there is deliberately no update or delete method (FR2). */
@Repository
public class EventRepository {
    private final Db db;

    public EventRepository(Db db) {
        this.db = db;
    }

    private static final RowMapper<LotEvent> EVENT = (rs, i) -> new LotEvent(rs.getLong("id"), rs.getLong("lot_id"),
            rs.getInt("seq"), rs.getString("type"), Instant.ofEpochMilli(rs.getLong("occurred_ms")),
            rs.getDouble("quantity"), rs.getString("unit"), nullableLong(rs, "facility_id"),
            nullableLong(rs, "line_id"), rs.getString("recorded_by"), rs.getString("group_ref"),
            rs.getString("payload"), rs.getString("inputs"), rs.getString("prev_hash"), rs.getString("hash"),
            nullableLong(rs, "corrects_event_id"));

    private static Long nullableLong(ResultSet rs, String col) throws SQLException {
        long v = rs.getLong(col);
        return rs.wasNull() ? null : v;
    }

    public int nextSeq(long lotId) {
        Integer max = db.jdbc().sql("SELECT MAX(seq) FROM lot_event WHERE lot_id = :l").param("l", lotId)
                .query(Integer.class).optional().orElse(null);
        return max == null ? 1 : max + 1;
    }

    /** Hash of the newest event of the lot, or the genesis hash when it has none yet. */
    public String headHash(long lotId) {
        return db.jdbc().sql("SELECT hash FROM lot_event WHERE lot_id = :l ORDER BY seq DESC LIMIT 1")
                .param("l", lotId).query(String.class).optional().orElse(HashChain.GENESIS);
    }

    public long insert(LotEvent e) {
        return db.insert("""
                INSERT INTO lot_event(lot_id, seq, type, occurred_ms, quantity, unit, facility_id, line_id, recorded_by,
                                      group_ref, payload, inputs, prev_hash, hash, corrects_event_id)
                VALUES (:lot, :seq, :type, :ms, :q, :unit, :fac, :line, :by, :grp, :payload, :inputs, :prev, :hash, :corr)""",
                p("lot", e.lotId(), "seq", e.seq(), "type", e.type(), "ms", e.occurredAt().toEpochMilli(),
                        "q", e.quantity(), "unit", e.unit(), "fac", e.facilityId(), "line", e.lineId(),
                        "by", e.recordedBy(), "grp", e.groupRef(), "payload", e.payload(), "inputs", e.inputs(),
                        "prev", e.prevHash(), "hash", e.hash(), "corr", e.correctsEventId()));
    }

    public List<LotEvent> byLot(long lotId) {
        return db.jdbc().sql("SELECT * FROM lot_event WHERE lot_id = :l ORDER BY seq").param("l", lotId)
                .query(EVENT).list();
    }

    public List<LotEvent> byLots(Collection<Long> lotIds) {
        if (lotIds.isEmpty()) {
            return List.of();
        }
        return db.jdbc().sql("SELECT * FROM lot_event WHERE lot_id IN (:ids) ORDER BY lot_id, seq")
                .param("ids", lotIds).query(EVENT).list();
    }

    public void addFlag(long eventId, String code, String message) {
        db.insert("INSERT INTO event_flag(event_id, code, message) VALUES (:e, :c, :m)",
                p("e", eventId, "c", code, "m", message));
    }

    public List<EventFlag> allFlags() {
        return db.jdbc().sql("""
                SELECT f.event_id, l.code AS lot_code, f.code, f.message FROM event_flag f
                JOIN lot_event e ON e.id = f.event_id JOIN lot l ON l.id = e.lot_id ORDER BY f.id""")
                .query((rs, i) -> new EventFlag(rs.getLong("event_id"), rs.getString("lot_code"),
                        rs.getString("code"), rs.getString("message"))).list();
    }

    public List<EventFlag> flagsOfLots(Collection<Long> lotIds) {
        if (lotIds.isEmpty()) {
            return List.of();
        }
        return db.jdbc().sql("""
                SELECT f.event_id, l.code AS lot_code, f.code, f.message FROM event_flag f
                JOIN lot_event e ON e.id = f.event_id JOIN lot l ON l.id = e.lot_id
                WHERE l.id IN (:ids) ORDER BY f.id""").param("ids", lotIds)
                .query((rs, i) -> new EventFlag(rs.getLong("event_id"), rs.getString("lot_code"),
                        rs.getString("code"), rs.getString("message"))).list();
    }
}
