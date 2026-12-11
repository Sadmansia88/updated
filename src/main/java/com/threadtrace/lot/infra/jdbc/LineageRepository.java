package com.threadtrace.lot.infra.jdbc;

import com.threadtrace.lot.domain.LotModels.Edge;
import com.threadtrace.shared.Db;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.threadtrace.shared.Db.p;

/**
 * FR3 / QA1: lineage queries with recursive CTEs over the lot_edge table (ADR-002).
 * Both directions walk an index (child or parent), expand level by level, and are bounded by maxDepth.
 */
@Repository
public class LineageRepository {
    private final Db db;

    public LineageRepository(Db db) {
        this.db = db;
    }

    public long insertEdge(long eventId, long childLotId, long parentLotId, double quantity, double massKg,
                           double pieces) {
        return db.insert("""
                INSERT INTO lot_edge(event_id, child_lot_id, parent_lot_id, quantity, mass_kg, pieces)
                VALUES (:e, :c, :p, :q, :m, :pc)""",
                p("e", eventId, "c", childLotId, "p", parentLotId, "q", quantity, "m", massKg, "pc", pieces));
    }

    /** Every edge on the way back from the lot to its sources, with the shortest depth at which it was reached. */
    public List<Edge> backward(long lotId, int maxDepth) {
        return db.jdbc().sql("""
                WITH RECURSIVE bwd(edge_id, parent_id, depth) AS (
                    SELECT e.id, e.parent_lot_id, 1 FROM lot_edge e WHERE e.child_lot_id = :root
                    UNION ALL
                    SELECT e.id, e.parent_lot_id, b.depth + 1
                    FROM lot_edge e JOIN bwd b ON e.child_lot_id = b.parent_id
                    WHERE b.depth < :max
                )
                SELECT e.id, e.event_id, e.child_lot_id, e.parent_lot_id, e.quantity, e.mass_kg, e.pieces,
                       MIN(b.depth) AS depth
                FROM bwd b JOIN lot_edge e ON e.id = b.edge_id
                GROUP BY e.id, e.event_id, e.child_lot_id, e.parent_lot_id, e.quantity, e.mass_kg, e.pieces
                ORDER BY MIN(b.depth), e.id""")
                .param("root", lotId).param("max", maxDepth).query(EDGE).list();
    }

    /** Every edge from the lot forward to everything made from it. */
    public List<Edge> forward(long lotId, int maxDepth) {
        return db.jdbc().sql("""
                WITH RECURSIVE fwd(edge_id, child_id, depth) AS (
                    SELECT e.id, e.child_lot_id, 1 FROM lot_edge e WHERE e.parent_lot_id = :root
                    UNION ALL
                    SELECT e.id, e.child_lot_id, f.depth + 1
                    FROM lot_edge e JOIN fwd f ON e.parent_lot_id = f.child_id
                    WHERE f.depth < :max
                )
                SELECT e.id, e.event_id, e.child_lot_id, e.parent_lot_id, e.quantity, e.mass_kg, e.pieces,
                       MIN(f.depth) AS depth
                FROM fwd f JOIN lot_edge e ON e.id = f.edge_id
                GROUP BY e.id, e.event_id, e.child_lot_id, e.parent_lot_id, e.quantity, e.mass_kg, e.pieces
                ORDER BY MIN(f.depth), e.id""")
                .param("root", lotId).param("max", maxDepth).query(EDGE).list();
    }

    /** Sum of mass and pieces over ALL outgoing edges of each parent: the denominators for allocation. */
    public Map<Long, double[]> parentTotals(Collection<Long> parentIds) {
        Map<Long, double[]> out = new HashMap<>();
        if (parentIds.isEmpty()) {
            return out;
        }
        db.jdbc().sql("""
                SELECT parent_lot_id, SUM(mass_kg) AS m, SUM(pieces) AS pc FROM lot_edge
                WHERE parent_lot_id IN (:ids) GROUP BY parent_lot_id""").param("ids", parentIds)
                .query((rs, i) -> {
                    out.put(rs.getLong("parent_lot_id"), new double[]{rs.getDouble("m"), rs.getDouble("pc")});
                    return 0;
                }).list();
        return out;
    }

    private static final org.springframework.jdbc.core.RowMapper<Edge> EDGE = (rs, i) -> new Edge(rs.getLong("id"),
            rs.getLong("event_id"), rs.getLong("child_lot_id"), rs.getLong("parent_lot_id"), rs.getDouble("quantity"),
            rs.getDouble("mass_kg"), rs.getDouble("pieces"), rs.getInt("depth"));
}
