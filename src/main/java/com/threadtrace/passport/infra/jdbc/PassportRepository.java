package com.threadtrace.passport.infra.jdbc;

import com.threadtrace.passport.domain.StoredPassport;
import com.threadtrace.shared.Db;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

import static com.threadtrace.shared.Db.p;

/** Read model of passports (CQRS read side). Versions are only ever inserted. */
@Repository
public class PassportRepository {
    private final Db db;

    public PassportRepository(Db db) {
        this.db = db;
    }

    private static final RowMapper<StoredPassport> ROW = (rs, i) -> new StoredPassport(rs.getString("passport_key"),
            rs.getInt("version"), rs.getString("shipment_ref"), rs.getString("style_code"), rs.getString("brand_code"),
            rs.getString("content"), rs.getString("content_hash"), rs.getString("integrity_root"),
            rs.getString("lot_heads"), rs.getLong("created_ms"));

    public void insert(StoredPassport s) {
        db.insert("""
                INSERT INTO passport(passport_key, version, shipment_ref, style_code, brand_code, content, content_hash,
                                     integrity_root, lot_heads, created_ms)
                VALUES (:k, :v, :s, :st, :b, :c, :ch, :ir, :lh, :ms)""",
                p("k", s.key(), "v", s.version(), "s", s.shipmentRef(), "st", s.styleCode(), "b", s.brandCode(),
                        "c", s.content(), "ch", s.contentHash(), "ir", s.integrityRoot(), "lh", s.lotHeads(),
                        "ms", s.createdMs()));
    }

    public Optional<StoredPassport> latest(String key) {
        return db.jdbc().sql("SELECT * FROM passport WHERE passport_key = :k ORDER BY version DESC LIMIT 1")
                .param("k", key).query(ROW).optional();
    }

    public Optional<StoredPassport> version(String key, int version) {
        return db.jdbc().sql("SELECT * FROM passport WHERE passport_key = :k AND version = :v")
                .param("k", key).param("v", version).query(ROW).optional();
    }

    public List<Integer> versions(String key) {
        return db.jdbc().sql("SELECT version FROM passport WHERE passport_key = :k ORDER BY version")
                .param("k", key).query(Integer.class).list();
    }

    public List<String> keysForShipment(String shipmentRef) {
        return db.jdbc().sql("SELECT DISTINCT passport_key FROM passport WHERE shipment_ref = :s ORDER BY passport_key")
                .param("s", shipmentRef).query(String.class).list();
    }

    public List<String> allKeys() {
        return db.jdbc().sql("SELECT DISTINCT passport_key FROM passport ORDER BY passport_key").query(String.class).list();
    }

    public Optional<String> brandCodeOf(String key) {
        return db.jdbc().sql("SELECT brand_code FROM passport WHERE passport_key = :k LIMIT 1")
                .param("k", key).query(String.class).optional();
    }
}
