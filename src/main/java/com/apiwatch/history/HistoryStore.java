package com.apiwatch.history;

import com.apiwatch.monitoring.model.MonitorResult;
import java.nio.file.Path;
import java.sql.*;
import java.time.Instant;
import java.util.*;

/** One synchronized JDBC connection per CLI invocation. No URLs, headers or bodies are stored. */
public final class HistoryStore implements AutoCloseable {
    private final Connection db;
    public record Scope(String project, String environment) { }
    public record Entry(long id, String monitor, Instant checkedAt, String outcome, Integer status, long elapsedMillis) { }
    public record Stats(long total, long passed, long httpSamples, Double averageMillis, Long p95Millis) {
        public double successRate() { return total == 0 ? 0 : 100.0 * passed / total; }
    }
    public static Path databaseFor(Path config) {
        Path absolute = config.toAbsolutePath().normalize();
        return absolute.resolveSibling(absolute.getFileName() + ".apiwatch.sqlite3");
    }
    public HistoryStore(Path path) throws SQLException {
        db = DriverManager.getConnection("jdbc:sqlite:" + path.toAbsolutePath());
        try (var s = db.createStatement()) {
            s.execute("PRAGMA busy_timeout=5000");
            s.execute("PRAGMA foreign_keys=ON");
            s.execute("PRAGMA journal_mode=WAL");
            int version;
            try (var r = s.executeQuery("PRAGMA user_version")) { r.next(); version=r.getInt(1); }
            if (version > 1) throw new SQLException("Database schema is newer than this application.");
            s.execute("""
                CREATE TABLE IF NOT EXISTS checks (
                  id INTEGER PRIMARY KEY, project TEXT NOT NULL, environment TEXT NOT NULL,
                  monitor TEXT NOT NULL, checked_at INTEGER NOT NULL, outcome TEXT NOT NULL,
                  status INTEGER, elapsed_ms INTEGER NOT NULL CHECK(elapsed_ms >= 0)
                )
                """);
            s.execute("CREATE INDEX IF NOT EXISTS checks_scope ON checks(project,environment,monitor,checked_at DESC,id DESC)");
            s.execute("CREATE INDEX IF NOT EXISTS checks_time ON checks(project,environment,checked_at DESC,id DESC)");
            s.execute("PRAGMA user_version=1");
        } catch (SQLException | RuntimeException e) { try { db.close(); } catch (SQLException close) { e.addSuppressed(close); } throw e; }
    }
    public synchronized void record(Scope scope, String monitor, MonitorResult result) throws SQLException {
        if (result.outcome() == MonitorResult.Outcome.INTERRUPTED) return;
        insertCheck(scope, monitor, result);
    }
    private void insertCheck(Scope scope,String monitor,MonitorResult result) throws SQLException {
        try (var p=db.prepareStatement("INSERT INTO checks(project,environment,monitor,checked_at,outcome,status,elapsed_ms) VALUES(?,?,?,?,?,?,?)")) {
            p.setString(1,scope.project()); p.setString(2,scope.environment()); p.setString(3,monitor);
            p.setLong(4,result.checkedAt().toEpochMilli()); p.setString(5,result.outcome().name());
            if(result.statusCode()==null) p.setNull(6,Types.INTEGER); else p.setInt(6,result.statusCode());
            p.setLong(7,result.elapsedMillis()); p.executeUpdate();
        }
    }
    private static final String FILTER = " WHERE project=? AND environment=? AND (? IS NULL OR monitor=?) AND checked_at>=?";
    private static void bind(PreparedStatement p, Scope scope,String monitor,Instant since) throws SQLException {
        p.setString(1,scope.project()); p.setString(2,scope.environment()); p.setString(3,monitor); p.setString(4,monitor); p.setLong(5,since.toEpochMilli());
    }
    public synchronized List<Entry> history(Scope scope,String monitor,Instant since,int limit) throws SQLException {
        if(limit<1 || limit>1000) throw new IllegalArgumentException("Limit must be 1-1000.");
        try(var p=db.prepareStatement("SELECT id,monitor,checked_at,outcome,status,elapsed_ms FROM checks"+FILTER+" ORDER BY checked_at DESC,id DESC LIMIT ?")) {
            bind(p,scope,monitor,since);p.setInt(6,limit);
            try(var r=p.executeQuery()) { var list=new ArrayList<Entry>(); while(r.next()) {
                int code=r.getInt("status"); Integer status=r.wasNull()?null:code;
                list.add(new Entry(r.getLong("id"),r.getString("monitor"),Instant.ofEpochMilli(r.getLong("checked_at")),r.getString("outcome"),status,r.getLong("elapsed_ms")));
            } return List.copyOf(list); }
        }
    }
    /** Exact nearest-rank P95; latency includes checks with a completed HTTP response only. */
    public synchronized Stats stats(Scope scope,String monitor,Instant since) throws SQLException {
        // A single SQL statement keeps aggregate and percentile on the same read snapshot.
        String sql="""
            WITH filtered AS (SELECT outcome,status,elapsed_ms FROM checks
            """+FILTER+"""
            ), aggregate AS (SELECT COUNT(*) AS total, COALESCE(SUM(CASE WHEN outcome='PASSED' THEN 1 ELSE 0 END),0) AS passed,
                COUNT(status) AS samples, AVG(CASE WHEN status IS NOT NULL THEN elapsed_ms END) AS avg_ms FROM filtered)
            SELECT total,passed,samples,avg_ms,
              (SELECT elapsed_ms FROM filtered WHERE status IS NOT NULL ORDER BY elapsed_ms
               LIMIT 1 OFFSET (SELECT MAX(0,(samples*95+99)/100-1) FROM aggregate)) AS p95 FROM aggregate
            """;
        try(var p=db.prepareStatement(sql)) {
            bind(p,scope,monitor,since);
            try(var r=p.executeQuery()) { r.next(); double avg=r.getDouble("avg_ms"); Double average=r.wasNull()?null:avg;
                long value=r.getLong("p95"); Long p95=r.wasNull()?null:value;
                return new Stats(r.getLong("total"),r.getLong("passed"),r.getLong("samples"),average,p95);
            }
        }
    }
    @Override public synchronized void close() throws SQLException { db.close(); }
}
