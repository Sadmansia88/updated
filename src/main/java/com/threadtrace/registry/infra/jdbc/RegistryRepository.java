package com.threadtrace.registry.infra.jdbc;

import com.threadtrace.registry.domain.RegistryModels.*;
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
public class RegistryRepository {
    private final Db db;

    public RegistryRepository(Db db) {
        this.db = db;
    }

    private static final RowMapper<Brand> BRAND = (rs, i) -> new Brand(rs.getLong("id"), rs.getString("code"), rs.getString("name"));

    private static final RowMapper<Party> PARTY = (rs, i) -> new Party(rs.getLong("id"), rs.getString("code"),
            rs.getString("name"), rs.getString("kind"), rs.getString("supplier_type"), rs.getString("country"),
            rs.getString("city"), rs.getString("address_exact"), integer(rs, "worker_count"),
            dbl(rs, "lat"), dbl(rs, "lon"));

    private static final RowMapper<Style> STYLE = (rs, i) -> new Style(rs.getLong("id"), rs.getString("code"),
            rs.getLong("brand_id"), rs.getString("name"), rs.getString("care"), rs.getString("repair"),
            rs.getString("end_of_life"));

    private static final RowMapper<Shipment> SHIPMENT = (rs, i) -> new Shipment(rs.getLong("id"), rs.getString("ref"),
            rs.getLong("brand_id"), rs.getString("buyer_name"), rs.getString("destination_country"),
            rs.getObject("shipped_on", LocalDate.class));

    private static Integer integer(ResultSet rs, String col) throws SQLException {
        int v = rs.getInt(col);
        return rs.wasNull() ? null : v;
    }

    private static Double dbl(ResultSet rs, String col) throws SQLException {
        double v = rs.getDouble(col);
        return rs.wasNull() ? null : v;
    }

    // ---- brands
    public long insertBrand(String code, String name) {
        return db.insert("INSERT INTO brand(code, name) VALUES (:code, :name)", p("code", code, "name", name));
    }

    public Optional<Brand> brandByCode(String code) {
        return db.jdbc().sql("SELECT * FROM brand WHERE code = :c").param("c", code).query(BRAND).optional();
    }

    public Optional<Brand> brandById(long id) {
        return db.jdbc().sql("SELECT * FROM brand WHERE id = :id").param("id", id).query(BRAND).optional();
    }

    // ---- parties
    public long insertParty(Party x) {
        return db.insert("""
                INSERT INTO party(code, name, kind, supplier_type, country, city, address_exact, worker_count, lat, lon)
                VALUES (:code, :name, :kind, :st, :country, :city, :addr, :workers, :lat, :lon)""",
                p("code", x.code(), "name", x.name(), "kind", x.kind(), "st", x.supplierType(),
                        "country", x.country(), "city", x.city(), "addr", x.addressExact(),
                        "workers", x.workerCount(), "lat", x.lat(), "lon", x.lon()));
    }

    public Optional<Party> partyByCode(String code) {
        return db.jdbc().sql("SELECT * FROM party WHERE code = :c").param("c", code).query(PARTY).optional();
    }

    public Optional<Party> partyById(long id) {
        return db.jdbc().sql("SELECT * FROM party WHERE id = :id").param("id", id).query(PARTY).optional();
    }

    public List<Party> partiesByIds(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return db.jdbc().sql("SELECT * FROM party WHERE id IN (:ids)").param("ids", ids).query(PARTY).list();
    }

    public List<Party> allParties() {
        return db.jdbc().sql("SELECT * FROM party ORDER BY code").query(PARTY).list();
    }

    // ---- lines
    public long insertLine(long factoryId, String code, String name) {
        return db.insert("INSERT INTO production_line(factory_id, code, name) VALUES (:f, :c, :n)",
                p("f", factoryId, "c", code, "n", name));
    }

    public Optional<ProductionLine> lineByCode(String code) {
        return db.jdbc().sql("SELECT * FROM production_line WHERE code = :c").param("c", code)
                .query((rs, i) -> new ProductionLine(rs.getLong("id"), rs.getLong("factory_id"),
                        rs.getString("code"), rs.getString("name"))).optional();
    }

    public List<ProductionLine> linesOf(long factoryId) {
        return db.jdbc().sql("SELECT * FROM production_line WHERE factory_id = :f ORDER BY code").param("f", factoryId)
                .query((rs, i) -> new ProductionLine(rs.getLong("id"), rs.getLong("factory_id"),
                        rs.getString("code"), rs.getString("name"))).list();
    }

    // ---- styles
    public long insertStyle(String code, long brandId, String name, String care, String repair, String eol) {
        return db.insert("""
                INSERT INTO style(code, brand_id, name, care, repair, end_of_life)
                VALUES (:c, :b, :n, :care, :repair, :eol)""",
                p("c", code, "b", brandId, "n", name, "care", care, "repair", repair, "eol", eol));
    }

    public Optional<Style> styleByCode(String code) {
        return db.jdbc().sql("SELECT * FROM style WHERE code = :c").param("c", code).query(STYLE).optional();
    }

    // ---- shipments
    public long insertShipment(String ref, long brandId, String buyer, String country, LocalDate on) {
        return db.insert("""
                INSERT INTO shipment(ref, brand_id, buyer_name, destination_country, shipped_on)
                VALUES (:r, :b, :buyer, :cc, :d)""",
                p("r", ref, "b", brandId, "buyer", buyer, "cc", country, "d", on));
    }

    public Optional<Shipment> shipmentByRef(String ref) {
        return db.jdbc().sql("SELECT * FROM shipment WHERE ref = :r").param("r", ref).query(SHIPMENT).optional();
    }

    public Optional<Shipment> shipmentById(long id) {
        return db.jdbc().sql("SELECT * FROM shipment WHERE id = :id").param("id", id).query(SHIPMENT).optional();
    }
}
