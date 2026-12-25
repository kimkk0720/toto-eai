package com.toto.eai.history;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.stereotype.Repository;

/** 주문 DB가 롤백되거나 접속이 안 돼도 남도록 별도 H2에 기록한다 */
@Repository
public class HistoryRepository {
    private static final Logger log = LoggerFactory.getLogger(HistoryRepository.class);
    private static final String COLUMNS =
            "trace_id, order_id, source_key, stage, result, message, created_at";
    private static final RowMapper<HistoryEntry> MAPPER = (rs, n) -> new HistoryEntry(
            rs.getString("trace_id"), rs.getString("order_id"), rs.getString("source_key"),
            Stage.valueOf(rs.getString("stage")), HistoryResult.valueOf(rs.getString("result")),
            rs.getString("message"), rs.getTimestamp("created_at").toLocalDateTime());

    private final JdbcTemplate jdbc;

    public HistoryRepository(@Value("${app.history.url}") String url) {
        this.jdbc = new JdbcTemplate(new DriverManagerDataSource(url, "sa", ""));
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS process_history (
                    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                    trace_id VARCHAR(36) NOT NULL, order_id VARCHAR(100), source_key VARCHAR(300),
                    stage VARCHAR(20) NOT NULL, result VARCHAR(20) NOT NULL,
                    message VARCHAR(1000), created_at TIMESTAMP NOT NULL)""");
        jdbc.execute("CREATE INDEX IF NOT EXISTS ix_history_order ON process_history(order_id)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS ix_history_trace ON process_history(trace_id)");
    }

    /** 이력 기록 실패가 주문 처리를 실패로 만들면 안 되므로 로그만 남긴다 */
    public void record(List<HistoryEntry> entries) {
        try {
            jdbc.batchUpdate("INSERT INTO process_history (" + COLUMNS + ") VALUES (?,?,?,?,?,?,?)",
                    entries.stream().map(e -> new Object[] {e.traceId(), e.orderId(),
                            cut(e.sourceKey(), 300), e.stage().name(), e.result().name(),
                            cut(e.message(), 1000), Timestamp.valueOf(e.createdAt())}).toList());
        } catch (DataAccessException ex) {
            log.error("이력 기록 실패: {}", entries, ex);
        }
    }

    /** 주문번호가 붙기 전의 수신·검증 기록까지 이어서 보여준다 */
    public List<HistoryEntry> findByOrderId(String orderId) {
        return jdbc.query("SELECT " + COLUMNS + """
                 FROM process_history h
                WHERE order_id = ?
                   OR (order_id IS NULL
                       AND trace_id IN (SELECT trace_id FROM process_history WHERE order_id = ?)
                       AND (source_key IS NULL OR EXISTS (
                            SELECT 1 FROM process_history o WHERE o.order_id = ?
                               AND o.trace_id = h.trace_id AND o.source_key = h.source_key)))
                ORDER BY id""", MAPPER, orderId, orderId, orderId);
    }

    /** 해당 단계를 한 번이라도 성공한 주문 */
    public Set<String> findSucceededOrderIds(Stage stage) {
        return new HashSet<>(jdbc.queryForList("SELECT DISTINCT order_id FROM process_history "
                + "WHERE order_id IS NOT NULL AND stage = ? AND result = ?",
                String.class, stage.name(), HistoryResult.SUCCESS.name()));
    }

    public int countFailures(String orderId, Stage stage) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM process_history "
                + "WHERE order_id = ? AND stage = ? AND result = ?",
                Integer.class, orderId, stage.name(), HistoryResult.FAIL.name());
    }

    public List<HistoryEntry> search(String traceId, String sourceKey, HistoryResult result, int limit) {
        StringBuilder sql = new StringBuilder("SELECT " + COLUMNS + " FROM process_history WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (traceId != null) {
            sql.append(" AND trace_id = ?");
            args.add(traceId);
        }
        if (sourceKey != null) {
            sql.append(" AND source_key = ?");
            args.add(sourceKey);
        }
        if (result != null) {
            sql.append(" AND result = ?");
            args.add(result.name());
        }
        sql.append(" ORDER BY id DESC LIMIT ?");
        args.add(Math.min(Math.max(limit, 1), 1000));
        return jdbc.query(sql.toString(), MAPPER, args.toArray());
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
