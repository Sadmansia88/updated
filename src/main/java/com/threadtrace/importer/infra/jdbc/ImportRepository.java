package com.threadtrace.importer.infra.jdbc;

import com.threadtrace.shared.Db;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

import static com.threadtrace.shared.Db.p;

@Repository
public class ImportRepository {
    public record Job(long id, String kind, String fileName, int totalRows, int accepted, int rejected, String status) {
    }

    public record Reject(int row, String reason, String raw) {
    }

    private final Db db;

    public ImportRepository(Db db) {
        this.db = db;
    }

    public long insertJob(String kind, String fileName, int total, long startedMs) {
        return db.insert("""
                INSERT INTO import_job(kind, file_name, total_rows, accepted, rejected, status, started_ms)
                VALUES (:k, :f, :t, 0, 0, 'RUNNING', :ms)""", p("k", kind, "f", fileName, "t", total, "ms", startedMs));
    }

    public void finishJob(long id, int accepted, int rejected, String status) {
        db.jdbc().sql("UPDATE import_job SET accepted = :a, rejected = :r, status = :s WHERE id = :id")
                .param("a", accepted).param("r", rejected).param("s", status).param("id", id).update();
    }

    public void insertReject(long jobId, int rowNo, String reason, String raw) {
        db.jdbc().sql("INSERT INTO import_reject(job_id, row_no, reason, raw) VALUES (:j, :n, :r, :raw)")
                .param("j", jobId).param("n", rowNo).param("r", cut(reason, 500)).param("raw", raw).update();
    }

    public Optional<Job> job(long id) {
        return db.jdbc().sql("SELECT * FROM import_job WHERE id = :id").param("id", id)
                .query((rs, i) -> new Job(rs.getLong("id"), rs.getString("kind"), rs.getString("file_name"),
                        rs.getInt("total_rows"), rs.getInt("accepted"), rs.getInt("rejected"), rs.getString("status")))
                .optional();
    }

    public List<Reject> rejects(long jobId) {
        return db.jdbc().sql("SELECT row_no, reason, raw FROM import_reject WHERE job_id = :j ORDER BY row_no")
                .param("j", jobId)
                .query((rs, i) -> new Reject(rs.getInt("row_no"), rs.getString("reason"), rs.getString("raw"))).list();
    }

    private static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
