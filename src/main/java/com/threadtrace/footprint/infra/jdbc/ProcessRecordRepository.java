package com.threadtrace.footprint.infra.jdbc;

import com.threadtrace.shared.Db;
import org.springframework.stereotype.Repository;

import java.util.List;

import static com.threadtrace.shared.Db.p;

@Repository
public class ProcessRecordRepository {
    private final Db db;

    public ProcessRecordRepository(Db db) {
        this.db = db;
    }

    public record ProcessRec(double waterL, double energyKwh, String energyFactor, double materialKg,
                             String materialFactor) {
    }

    public void insert(long lotId, double waterL, double energyKwh, String energyFactor, double materialKg,
                       String materialFactor) {
        db.insert("""
                INSERT INTO process_record(lot_id, water_l, energy_kwh, energy_factor, material_kg, material_factor)
                VALUES (:l, :w, :e, :ef, :m, :mf)""",
                p("l", lotId, "w", waterL, "e", energyKwh, "ef", energyFactor, "m", materialKg, "mf", materialFactor));
    }

    public List<ProcessRec> ofLot(long lotId) {
        return db.jdbc().sql("SELECT * FROM process_record WHERE lot_id = :l").param("l", lotId)
                .query((rs, i) -> new ProcessRec(rs.getDouble("water_l"), rs.getDouble("energy_kwh"),
                        rs.getString("energy_factor"), rs.getDouble("material_kg"), rs.getString("material_factor")))
                .list();
    }
}
