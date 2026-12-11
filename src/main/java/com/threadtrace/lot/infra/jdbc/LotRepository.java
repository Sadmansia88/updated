package com.threadtrace.lot.infra.jdbc;

import com.threadtrace.lot.domain.Lot;
import com.threadtrace.lot.domain.LotModels.ShipmentItem;
import com.threadtrace.lot.domain.LotModels.ShipmentLink;
import com.threadtrace.lot.domain.LotStatus;
import com.threadtrace.lot.domain.Unit;
import com.threadtrace.shared.Db;
import com.threadtrace.shared.Json;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.threadtrace.shared.Db.p;

@Repository
public class LotRepository {
    private final Db db;

    public LotRepository(Db db) {
        this.db = db;
    }

    static final RowMapper<Lot> LOT = (rs, i) -> new Lot(rs.getLong("id"), rs.getString("code"), rs.getString("kind"),
            Unit.valueOf(rs.getString("unit")), rs.getDouble("unit_mass_kg"), rs.getDouble("pieces_per_unit"),
            rs.getDouble("initial_quantity"), rs.getDouble("remaining"), LotStatus.valueOf(rs.getString("status")),
            nullableLong(rs, "brand_id"), rs.getString("style_code"), nullableLong(rs, "supplier_id"),
            nullableLong(rs, "facility_id"), rs.getString("origin_step"), Json.map(rs.getString("attributes")));

    private static Long nullableLong(ResultSet rs, String col) throws SQLException {
        long v = rs.getLong(col);
        return rs.wasNull() ? null : v;
    }

    public long insert(String code, String kind, Unit unit, double unitMassKg, double piecesPerUnit, double quantity,
                       Long brandId, String styleCode, Long supplierId, Long facilityId, String originStep,
                       Map<String, Object> attributes) {
        return db.insert("""
                INSERT INTO lot(code, kind, unit, unit_mass_kg, pieces_per_unit, initial_quantity, remaining, status,
                                brand_id, style_code, supplier_id, facility_id, origin_step, attributes)
                VALUES (:code, :kind, :unit, :um, :ppu, :q, :q, 'ACTIVE', :brand, :style, :sup, :fac, :step, :attrs)""",
                p("code", code, "kind", kind, "unit", unit.name(), "um", unitMassKg, "ppu", piecesPerUnit, "q", quantity,
                        "brand", brandId, "style", styleCode, "sup", supplierId, "fac", facilityId, "step", originStep,
                        "attrs", Json.write(attributes)));
    }

    public Optional<Lot> byCode(String code) {
        return db.jdbc().sql("SELECT * FROM lot WHERE code = :c").param("c", code).query(LOT).optional();
    }

    public Optional<Lot> byId(long id) {
        return db.jdbc().sql("SELECT * FROM lot WHERE id = :id").param("id", id).query(LOT).optional();
    }

    public List<Lot> byIds(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return db.jdbc().sql("SELECT * FROM lot WHERE id IN (:ids)").param("ids", ids).query(LOT).list();
    }

    public List<Lot> all() {
        return db.jdbc().sql("SELECT * FROM lot ORDER BY code").query(LOT).list();
    }

    public List<Lot> bySupplier(long supplierId) {
        return db.jdbc().sql("SELECT * FROM lot WHERE supplier_id = :s").param("s", supplierId).query(LOT).list();
    }

    public List<Lot> withSupplier() {
        return db.jdbc().sql("SELECT * FROM lot WHERE supplier_id IS NOT NULL ORDER BY code").query(LOT).list();
    }

    public List<Lot> cartonsOfStyle(String styleCode) {
        return db.jdbc().sql("SELECT * FROM lot WHERE style_code = :s AND unit = 'CARTON' ORDER BY code")
                .param("s", styleCode).query(LOT).list();
    }

    /** Lots that were created by a non-receive step but have no parent lot: their origin is unknown. */
    public List<Lot> orphans(Collection<String> receiveSteps) {
        return db.jdbc().sql("""
                SELECT * FROM lot l WHERE UPPER(l.origin_step) NOT IN (:steps)
                AND NOT EXISTS (SELECT 1 FROM lot_edge e WHERE e.child_lot_id = l.id) ORDER BY l.code""")
                .param("steps", receiveSteps.isEmpty() ? List.of("-") : receiveSteps).query(LOT).list();
    }

    public void updateProjection(long id, double remaining, LotStatus status) {
        db.jdbc().sql("UPDATE lot SET remaining = :r, status = :s WHERE id = :id")
                .param("r", remaining).param("s", status.name()).param("id", id).update();
    }

    public boolean exists(String code) {
        Integer n = db.jdbc().sql("SELECT COUNT(*) FROM lot WHERE code = :c").param("c", code).query(Integer.class).single();
        return n != null && n > 0;
    }

    // ---- shipments
    public void addShipmentItem(long shipmentId, long lotId, double quantity) {
        db.insert("INSERT INTO shipment_item(shipment_id, lot_id, quantity) VALUES (:s, :l, :q)",
                p("s", shipmentId, "l", lotId, "q", quantity));
    }

    public List<ShipmentItem> shipmentItems(long shipmentId) {
        return db.jdbc().sql("""
                SELECT l.*, si.quantity AS item_qty FROM shipment_item si JOIN lot l ON l.id = si.lot_id
                WHERE si.shipment_id = :s ORDER BY l.code""").param("s", shipmentId)
                .query((rs, i) -> new ShipmentItem(LOT.mapRow(rs, i), rs.getDouble("item_qty"))).list();
    }

    public List<ShipmentLink> shipmentLinks(Collection<Long> lotIds) {
        if (lotIds.isEmpty()) {
            return List.of();
        }
        return db.jdbc().sql("""
                SELECT si.lot_id, s.ref, s.buyer_name, s.destination_country FROM shipment_item si
                JOIN shipment s ON s.id = si.shipment_id WHERE si.lot_id IN (:ids) ORDER BY s.ref""")
                .param("ids", lotIds)
                .query((rs, i) -> new ShipmentLink(rs.getLong("lot_id"), rs.getString("ref"),
                        rs.getString("buyer_name"), rs.getString("destination_country"))).list();
    }
}
