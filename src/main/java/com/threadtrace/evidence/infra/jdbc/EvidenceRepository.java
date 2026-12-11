package com.threadtrace.evidence.infra.jdbc;

import com.threadtrace.evidence.domain.Alert;
import com.threadtrace.evidence.domain.Evidence;
import com.threadtrace.shared.Db;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static com.threadtrace.shared.Db.p;

@Repository
public class EvidenceRepository {
    private final Db db;

    public EvidenceRepository(Db db) {
        this.db = db;
    }

    private static final RowMapper<Evidence> EV = (rs, i) -> new Evidence(rs.getLong("id"), rs.getString("type_code"),
            rs.getString("file_name"), rs.getString("storage_key"), rs.getString("issuer"), rs.getString("scope_type"),
            rs.getLong("scope_id"), rs.getObject("valid_from", LocalDate.class), rs.getObject("valid_to", LocalDate.class),
            dbl(rs, "certified_recycled_pct"), dbl(rs, "certified_organic_pct"), rs.getString("result"),
            rs.getLong("created_ms"));

    private static Double dbl(ResultSet rs, String col) throws SQLException {
        double v = rs.getDouble(col);
        return rs.wasNull() ? null : v;
    }

    public long insert(Evidence e) {
        return db.insert("""
                INSERT INTO evidence(type_code, file_name, storage_key, issuer, scope_type, scope_id, valid_from, valid_to,
                                     certified_recycled_pct, certified_organic_pct, result, created_ms)
                VALUES (:t, :fn, :sk, :iss, :st, :sid, :vf, :vt, :rec, :org, :res, :ms)""",
                p("t", e.typeCode(), "fn", e.fileName(), "sk", e.storageKey(), "iss", e.issuer(),
                        "st", e.scopeType(), "sid", e.scopeId(), "vf", e.validFrom(), "vt", e.validTo(),
                        "rec", e.certifiedRecycledPct(), "org", e.certifiedOrganicPct(), "res", e.result(),
                        "ms", e.createdMs()));
    }

    public Optional<Evidence> byId(long id) {
        return db.jdbc().sql("SELECT * FROM evidence WHERE id = :id").param("id", id).query(EV).optional();
    }

    public List<Evidence> forScope(String scopeType, long scopeId) {
        return db.jdbc().sql("SELECT * FROM evidence WHERE scope_type = :t AND scope_id = :id ORDER BY id")
                .param("t", scopeType).param("id", scopeId).query(EV).list();
    }

    /** Evidence that supports a lot: attached to the lot itself or to its supplier. */
    public List<Evidence> forLotOrSupplier(long lotId, Long supplierId) {
        return db.jdbc().sql("""
                SELECT * FROM evidence WHERE (scope_type = 'LOT' AND scope_id = :lot)
                OR (scope_type = 'SUPPLIER' AND scope_id = :sup) ORDER BY id""")
                .param("lot", lotId).param("sup", supplierId == null ? -1L : supplierId).query(EV).list();
    }

    public List<Evidence> forScopes(Collection<Long> lotIds, Collection<Long> supplierIds) {
        return db.jdbc().sql("""
                SELECT * FROM evidence WHERE (scope_type = 'LOT' AND scope_id IN (:lots))
                OR (scope_type = 'SUPPLIER' AND scope_id IN (:sups)) ORDER BY id""")
                .param("lots", lotIds.isEmpty() ? List.of(-1L) : lotIds)
                .param("sups", supplierIds.isEmpty() ? List.of(-1L) : supplierIds).query(EV).list();
    }

    /** Certificates (not test reports) whose validity ends inside [from, to]. */
    public List<Evidence> endingBetween(LocalDate from, LocalDate to) {
        return db.jdbc().sql("SELECT * FROM evidence WHERE result IS NULL AND valid_to >= :f AND valid_to <= :t ORDER BY valid_to")
                .param("f", from).param("t", to).query(EV).list();
    }

    public List<Evidence> endedBefore(LocalDate date) {
        return db.jdbc().sql("SELECT * FROM evidence WHERE result IS NULL AND valid_to < :d ORDER BY valid_to")
                .param("d", date).query(EV).list();
    }

    public List<Evidence> failedTests() {
        return db.jdbc().sql("SELECT * FROM evidence WHERE result = 'FAIL' ORDER BY id").query(EV).list();
    }

    // ---- alerts
    public boolean insertAlertIfAbsent(String kind, long evidenceId, String message, long ms) {
        Integer n = db.jdbc().sql("SELECT COUNT(*) FROM alert WHERE kind = :k AND evidence_id = :e")
                .param("k", kind).param("e", evidenceId).query(Integer.class).single();
        if (n != null && n > 0) {
            return false;
        }
        db.insert("INSERT INTO alert(kind, evidence_id, message, created_ms) VALUES (:k, :e, :m, :ms)",
                p("k", kind, "e", evidenceId, "m", message, "ms", ms));
        return true;
    }

    public List<Alert> alerts() {
        return db.jdbc().sql("SELECT * FROM alert ORDER BY id")
                .query((rs, i) -> new Alert(rs.getLong("id"), rs.getString("kind"), rs.getLong("evidence_id"),
                        rs.getString("message"), rs.getLong("created_ms"))).list();
    }
}
