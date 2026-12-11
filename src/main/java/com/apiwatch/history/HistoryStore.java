package com.apiwatch.history;

import com.apiwatch.monitoring.model.MonitorResult;
import java.nio.file.Path;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import com.apiwatch.incident.IncidentPolicy;
import com.apiwatch.incident.IncidentPolicy.Transition;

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
            if (version > 4) throw new SQLException("Database schema is newer than this application.");
            s.execute("""
                CREATE TABLE IF NOT EXISTS checks (
                  id INTEGER PRIMARY KEY, project TEXT NOT NULL, environment TEXT NOT NULL,
                  monitor TEXT NOT NULL, checked_at INTEGER NOT NULL, outcome TEXT NOT NULL,
                  status INTEGER, elapsed_ms INTEGER NOT NULL CHECK(elapsed_ms >= 0)
                )
                """);
            s.execute("CREATE INDEX IF NOT EXISTS checks_scope ON checks(project,environment,monitor,checked_at DESC,id DESC)");
            s.execute("CREATE INDEX IF NOT EXISTS checks_time ON checks(project,environment,checked_at DESC,id DESC)");
            s.execute("""
                CREATE TABLE IF NOT EXISTS incidents (
                  id INTEGER PRIMARY KEY, project TEXT NOT NULL, environment TEXT NOT NULL,
                  monitor TEXT NOT NULL, opened_at INTEGER NOT NULL, resolved_at INTEGER,
                  opening_outcome TEXT NOT NULL, opening_status INTEGER, opening_check_id INTEGER NOT NULL REFERENCES checks(id),
                  resolving_check_id INTEGER REFERENCES checks(id)
                )
                """);
            s.execute("CREATE UNIQUE INDEX IF NOT EXISTS one_open_incident ON incidents(project,environment,monitor) WHERE resolved_at IS NULL");
            s.execute("CREATE INDEX IF NOT EXISTS incident_scope ON incidents(project,environment,opened_at DESC,id DESC)");
            s.execute("""
                CREATE TABLE IF NOT EXISTS incident_state (
                  project TEXT NOT NULL, environment TEXT NOT NULL, monitor TEXT NOT NULL,
                  failures INTEGER NOT NULL, successes INTEGER NOT NULL, open_id INTEGER REFERENCES incidents(id),
                  PRIMARY KEY(project,environment,monitor)
                )
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS notification_outbox (
                  id INTEGER PRIMARY KEY, incident_id INTEGER NOT NULL REFERENCES incidents(id),
                  project TEXT NOT NULL, environment TEXT NOT NULL, monitor TEXT NOT NULL,
                  transition TEXT NOT NULL, created_at INTEGER NOT NULL, webhook_env TEXT NOT NULL,
                  attempts INTEGER NOT NULL DEFAULT 0, delivered_at INTEGER,
                  UNIQUE(incident_id,transition)
                )
                """);
            s.execute("CREATE INDEX IF NOT EXISTS outbox_scope ON notification_outbox(project,environment,webhook_env,delivered_at,id)");
            s.execute("""
                CREATE TABLE IF NOT EXISTS drift_baselines (
                    project TEXT NOT NULL, environment TEXT NOT NULL, monitor TEXT NOT NULL,
                    fingerprint TEXT NOT NULL, captured_at INTEGER NOT NULL,
                    PRIMARY KEY(project,environment,monitor)
                )
                """);
            s.execute("PRAGMA user_version=4");
        } catch (SQLException | RuntimeException e) { try { db.close(); } catch (SQLException close) { e.addSuppressed(close); } throw e; }
    }
    public synchronized void record(Scope scope,String monitor,MonitorResult result) throws SQLException {
        record(scope,monitor,result,IncidentPolicy.DEFAULT);
    }
    public record Event(Transition transition,Long incidentId) { }
    public record Incident(long id,String monitor,Instant openedAt,Instant resolvedAt,String openingOutcome,Integer openingStatus,long openingCheckId,Long resolvingCheckId) { }
    private static final String KEY="project=? AND environment=? AND monitor=?";
    private static void key(PreparedStatement p,Scope scope,String monitor,int offset) throws SQLException {
        p.setString(offset,scope.project());p.setString(offset+1,scope.environment());p.setString(offset+2,monitor);
    }
    /** History and incident transitions are committed together, including state across restarts. */
    public synchronized Event record(Scope scope,String monitor,MonitorResult result,IncidentPolicy policy) throws SQLException {
        return record(scope,monitor,result,policy,null);
    }
    public synchronized Event record(Scope scope,String monitor,MonitorResult result,IncidentPolicy policy,String webhookEnv) throws SQLException {
        if(result.outcome()==MonitorResult.Outcome.INTERRUPTED) return new Event(Transition.NONE,null);
        db.setAutoCommit(false);
        try {
            insertCheck(scope,monitor,result); // acquire SQLite write lock before reading incident state
            long checkId=lastId();
            Long openId=null; int failures=0,successes=0;
            try(var p=db.prepareStatement("SELECT failures,successes,open_id FROM incident_state WHERE "+KEY)) {
                key(p,scope,monitor,1);
                try(var r=p.executeQuery()) { if(r.next()) { failures=r.getInt(1);successes=r.getInt(2);long id=r.getLong(3);openId=r.wasNull()?null:id; } }
            }
            var decision=policy.advance(new IncidentPolicy.State(failures,successes,openId!=null),result.passed());
            Long eventId=null;
            // Lifecycle timestamps use observation/commit order rather than request start time.
            long now=Instant.now().toEpochMilli();
            switch(decision.transition()) {
                case OPENED -> {
                    try(var p=db.prepareStatement("INSERT INTO incidents(project,environment,monitor,opened_at,opening_outcome,opening_status,opening_check_id) VALUES(?,?,?,?,?,?,?)")) {
                        key(p,scope,monitor,1);p.setLong(4,now);p.setString(5,result.outcome().name());
                        if(result.statusCode()==null)p.setNull(6,Types.INTEGER);else p.setInt(6,result.statusCode());p.setLong(7,checkId);p.executeUpdate();
                    }
                    openId=lastId();eventId=openId;
                }
                case RESOLVED -> {
                    try(var p=db.prepareStatement("UPDATE incidents SET resolved_at=MAX(opened_at,?),resolving_check_id=? WHERE id=? AND resolved_at IS NULL")) {
                        p.setLong(1,now);p.setLong(2,checkId);p.setLong(3,openId);
                        if(p.executeUpdate()!=1) throw new SQLException("Incident state inconsistent.");
                    }
                    eventId=openId;openId=null;
                }
                case NONE -> { }
            }
            try(var p=db.prepareStatement("INSERT INTO incident_state(project,environment,monitor,failures,successes,open_id) VALUES(?,?,?,?,?,?) ON CONFLICT(project,environment,monitor) DO UPDATE SET failures=excluded.failures,successes=excluded.successes,open_id=excluded.open_id")) {
                key(p,scope,monitor,1);p.setInt(4,decision.state().failures());p.setInt(5,decision.state().successes());
                if(openId==null)p.setNull(6,Types.INTEGER);else p.setLong(6,openId);p.executeUpdate();
            }
            if(eventId!=null && webhookEnv!=null) {
                try(var p=db.prepareStatement("INSERT INTO notification_outbox(incident_id,project,environment,monitor,transition,created_at,webhook_env) VALUES(?,?,?,?,?,?,?)")) {
                    p.setLong(1,eventId);key(p,scope,monitor,2);p.setString(5,decision.transition().name());p.setLong(6,now);p.setString(7,webhookEnv);p.executeUpdate();
                }
            }
            db.commit();return new Event(decision.transition(),eventId);
        } catch(SQLException | RuntimeException e) {
            try { db.rollback(); } catch(SQLException rollback) { e.addSuppressed(rollback); }
            throw e;
        } finally { db.setAutoCommit(true); }
    }
    public record Notification(long id,long incidentId,String monitor,String transition,Instant createdAt,int attempts) { }
    public synchronized List<Notification> pending(Scope scope,String env,Long incidentId,int limit) throws SQLException {
        if(limit<1 || limit>1000) throw new IllegalArgumentException("Invalid notification limit.");
        try(var p=db.prepareStatement("SELECT id,incident_id,monitor,transition,created_at,attempts FROM notification_outbox WHERE project=? AND environment=? AND webhook_env=? AND delivered_at IS NULL AND (? IS NULL OR incident_id=?) ORDER BY id LIMIT ?")) {
            p.setString(1,scope.project());p.setString(2,scope.environment());p.setString(3,env);
            if(incidentId==null){p.setNull(4,Types.BIGINT);p.setNull(5,Types.BIGINT);}else{p.setLong(4,incidentId);p.setLong(5,incidentId);}p.setInt(6,limit);
            try(var r=p.executeQuery()) {var rows=new ArrayList<Notification>();while(r.next())rows.add(new Notification(r.getLong(1),r.getLong(2),r.getString(3),r.getString(4),Instant.ofEpochMilli(r.getLong(5)),r.getInt(6)));return List.copyOf(rows);}
        }
    }
    public synchronized void markAttempt(long id,boolean delivered) throws SQLException {
        try(var p=db.prepareStatement("UPDATE notification_outbox SET attempts=attempts+1,delivered_at=? WHERE id=? AND delivered_at IS NULL")) {
            if(delivered)p.setLong(1,Instant.now().toEpochMilli());else p.setNull(1,Types.BIGINT);p.setLong(2,id);p.executeUpdate();
        }
    }
    public synchronized String baseline(Scope scope,String monitor) throws SQLException {
        try(var p=db.prepareStatement("SELECT fingerprint FROM drift_baselines WHERE "+KEY)) {key(p,scope,monitor,1);try(var r=p.executeQuery()){return r.next()?r.getString(1):null;}}
    }
    public synchronized boolean captureBaseline(Scope scope,String monitor,String fingerprint,boolean replace) throws SQLException {
        String sql="INSERT INTO drift_baselines(project,environment,monitor,fingerprint,captured_at) VALUES(?,?,?,?,?) ON CONFLICT(project,environment,monitor) "+(replace?"DO UPDATE SET fingerprint=excluded.fingerprint,captured_at=excluded.captured_at":"DO NOTHING");
        try(var p=db.prepareStatement(sql)){key(p,scope,monitor,1);p.setString(4,fingerprint);p.setLong(5,Instant.now().toEpochMilli());return p.executeUpdate()==1;}
    }
    private long lastId() throws SQLException {
        try(var s=db.createStatement();var r=s.executeQuery("SELECT last_insert_rowid()")) {r.next();return r.getLong(1);}
    }
    public synchronized List<Incident> incidents(Scope scope,String monitor,String status,Long id,int limit) throws SQLException {
        if(limit<1 || limit>1000 || !Set.of("all","open","resolved").contains(status)) throw new IllegalArgumentException("Invalid incident filter.");
        String sql="SELECT * FROM incidents WHERE project=? AND environment=? AND (? IS NULL OR monitor=?) AND (? IS NULL OR id=?)";
        if(status.equals("open"))sql+=" AND resolved_at IS NULL";else if(status.equals("resolved"))sql+=" AND resolved_at IS NOT NULL";
        sql+=" ORDER BY opened_at DESC,id DESC LIMIT ?";
        try(var p=db.prepareStatement(sql)) {
            p.setString(1,scope.project());p.setString(2,scope.environment());p.setString(3,monitor);p.setString(4,monitor);
            if(id==null){p.setNull(5,Types.BIGINT);p.setNull(6,Types.BIGINT);}else{p.setLong(5,id);p.setLong(6,id);}p.setInt(7,limit);
            try(var r=p.executeQuery()) {var rows=new ArrayList<Incident>();while(r.next()) {
                long resolved=r.getLong("resolved_at");Instant resolvedAt=r.wasNull()?null:Instant.ofEpochMilli(resolved);
                int code=r.getInt("opening_status");Integer openingStatus=r.wasNull()?null:code;
                long resolving=r.getLong("resolving_check_id");Long resolvingId=r.wasNull()?null:resolving;
                rows.add(new Incident(r.getLong("id"),r.getString("monitor"),Instant.ofEpochMilli(r.getLong("opened_at")),resolvedAt,r.getString("opening_outcome"),openingStatus,r.getLong("opening_check_id"),resolvingId));
            }return List.copyOf(rows);}
        }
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
    /** Preserve all incident evidence and the latest result for every monitor. No automatic deletion. */
    public synchronized long prune(Scope scope,Instant cutoff,boolean confirm) throws SQLException {
        String where="""
            WHERE project=? AND environment=? AND checked_at<?
            AND NOT EXISTS (SELECT 1 FROM incidents i WHERE i.opening_check_id=checks.id OR i.resolving_check_id=checks.id)
            AND EXISTS (SELECT 1 FROM checks newer WHERE newer.project=checks.project AND newer.environment=checks.environment
              AND newer.monitor=checks.monitor AND (newer.checked_at>checks.checked_at OR (newer.checked_at=checks.checked_at AND newer.id>checks.id)))
            """;
        try(var p=db.prepareStatement((confirm?"DELETE FROM checks ":"SELECT COUNT(*) FROM checks ")+where)) {
            p.setString(1,scope.project());p.setString(2,scope.environment());p.setLong(3,cutoff.toEpochMilli());
            if(confirm)return p.executeUpdate();
            try(var r=p.executeQuery()){r.next();return r.getLong(1);}
        }
    }
    @Override public synchronized void close() throws SQLException { db.close(); }
}
