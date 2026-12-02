package com.example.api.common.logging;

import net.ttddyy.dsproxy.ExecutionInfo;
import net.ttddyy.dsproxy.QueryInfo;
import net.ttddyy.dsproxy.listener.QueryExecutionListener;
import net.ttddyy.dsproxy.proxy.ParameterSetOperation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 실행된 JDBC 쿼리를 같은 trace 안의 로그로 남긴다. 스팬은 datasource-micrometer 가 따로 만든다.
 *
 * <p>라이브러리 기본 로거 대신 이 리스너를 쓰는 이유는 바인딩 값 마스킹이다. 기본 로거는
 * {@code insert into member(..., password)} 의 비밀번호 해시까지 그대로 남긴다.
 * 여기서는 컬럼 이름이 민감하거나 값이 BCrypt 해시처럼 보이면 가린다.
 */
public class SqlCallTraceListener implements QueryExecutionListener {

    private static final Logger log = LoggerFactory.getLogger("call-trace.sql");

    private static final Pattern INSERT_COLUMNS =
            Pattern.compile("(?is)^\\s*insert\\s+into\\s+\\S+\\s*\\(([^)]*)\\)");
    private static final Pattern COLUMN_BEFORE_PLACEHOLDER =
            Pattern.compile("(?i)([\\w.]+)\\s*(?:=|<>|!=|<=|>=|<|>|\\s+like|\\s+in\\s*\\()\\s*\\?");
    private static final Pattern BCRYPT = Pattern.compile("^\\$2[abxy]?\\$\\d{2}\\$.{53}$");

    private final long slowQueryThresholdMs;
    private final int maxValueLength;

    public SqlCallTraceListener(long slowQueryThresholdMs, int maxValueLength) {
        this.slowQueryThresholdMs = slowQueryThresholdMs;
        this.maxValueLength = maxValueLength;
    }

    @Override
    public void beforeQuery(ExecutionInfo execInfo, List<QueryInfo> queryInfoList) {
        // 실행 후 한 번만 남긴다
    }

    @Override
    public void afterQuery(ExecutionInfo execInfo, List<QueryInfo> queryInfoList) {
        if (!log.isInfoEnabled()) {
            return;
        }
        for (QueryInfo queryInfo : queryInfoList) {
            String query = queryInfo.getQuery().replaceAll("\\s+", " ").trim();
            List<String> columns = placeholderColumns(query);
            List<String> paramSets = queryInfo.getParametersList().stream()
                    .map(ops -> formatParams(ops, columns))
                    .toList();
            String slow = execInfo.getElapsedTime() >= slowQueryThresholdMs ? " SLOW" : "";
            String batch = execInfo.isBatch() ? " batch=" + execInfo.getBatchSize() : "";
            if (execInfo.isSuccess()) {
                log.info("  · [sql] {}ms{}{} {} params={}", execInfo.getElapsedTime(), slow, batch, query, paramSets);
            } else {
                Throwable t = execInfo.getThrowable();
                log.info("  ✕ [sql] {}ms{} {} params={} error={}", execInfo.getElapsedTime(), batch, query, paramSets,
                        t == null ? "unknown" : t.getClass().getSimpleName() + ": " + t.getMessage());
            }
        }
    }

    /** ? 자리마다 대응하는 컬럼 이름(모르면 null). */
    static List<String> placeholderColumns(String query) {
        List<String> columns = new ArrayList<>();
        Matcher insert = INSERT_COLUMNS.matcher(query);
        if (insert.find()) {
            for (String column : insert.group(1).split(",")) {
                columns.add(column.trim().toLowerCase(Locale.ROOT));
            }
            return columns;
        }
        Matcher m = COLUMN_BEFORE_PLACEHOLDER.matcher(query);
        while (m.find()) {
            String column = m.group(1);
            int dot = column.lastIndexOf('.');
            columns.add((dot >= 0 ? column.substring(dot + 1) : column).toLowerCase(Locale.ROOT));
        }
        return columns;
    }

    private String formatParams(List<ParameterSetOperation> operations, List<String> columns) {
        List<ParameterSetOperation> sorted = operations.stream()
                .filter(op -> op.getArgs() != null && op.getArgs().length >= 2 && op.getArgs()[0] instanceof Integer)
                .sorted(Comparator.comparingInt(op -> (Integer) op.getArgs()[0]))
                .toList();
        List<String> values = new ArrayList<>(sorted.size());
        for (ParameterSetOperation op : sorted) {
            int index = (Integer) op.getArgs()[0];
            String column = (index - 1 < columns.size()) ? columns.get(index - 1) : null;
            Object value = op.getArgs()[1];
            values.add(maskIfNeeded(column, value));
        }
        return "(" + String.join(",", values) + ")";
    }

    String maskIfNeeded(String column, Object value) {
        if (value == null) {
            return "null";
        }
        String text = String.valueOf(value);
        if (LogValueFormatter.isSensitiveName(column) || BCRYPT.matcher(text).matches()) {
            return LogValueFormatter.MASK;
        }
        return text.length() <= maxValueLength ? text : text.substring(0, maxValueLength) + "…";
    }
}
