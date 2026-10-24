package io.pillopl.assistant;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The model's look into the legacy tables: one SELECT (or WITH … SELECT), at most {@link #MAX_ROWS} rows, a statement
 * timeout, in a read-only transaction that is always rolled back. The text is checked first ({@link #guarded}), the
 * read-only transaction is the second guard: even a statement the check missed cannot write.
 */
public class ReadOnlySql {

    public static final int MAX_ROWS = 50;

    static final int TIMEOUT_SECONDS = 5;

    private static final int MAX_VALUE = 300;

    private static final Pattern FORBIDDEN_WORDS = Pattern.compile(
            "\\b(insert|update|delete|merge|upsert|drop|alter|create|truncate|grant|revoke|copy|call|do|execute|"
                    + "prepare|deallocate|listen|notify|unlisten|vacuum|analyze|refresh|lock|set|reset|comment|"
                    + "security|cluster|reindex|discard|into|share|nowait|checkpoint|import|load)\\b");

    private static final Pattern FORBIDDEN_FUNCTIONS = Pattern.compile(
            "\\b(pg_\\w*|lo_\\w+|dblink\\w*|set_config|current_setting|query_to_xml\\w*|table_to_xml\\w*|"
                    + "cursor_to_xml\\w*|database_to_xml\\w*|schema_to_xml\\w*|txid_\\w+|nextval|setval)\\b");

    private static final Pattern STRING_LITERAL = Pattern.compile("'(?:[^']|'')*'");

    private final DataSource dataSource;

    public ReadOnlySql(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public record Rows(List<String> columns, List<List<Object>> rows, boolean truncated) {
    }

    /**
     * @return the statement wrapped with the row limit
     * @throws IllegalArgumentException with the reason in Polish, when the text is not one read-only query
     */
    public static String guarded(String sql) {
        if (sql == null || sql.isBlank()) {
            throw new IllegalArgumentException("Puste zapytanie");
        }
        String text = sql.strip();
        while (text.endsWith(";")) {
            text = text.substring(0, text.length() - 1).strip();
        }
        if (text.contains("--") || text.contains("/*")) {
            throw new IllegalArgumentException("Bez komentarzy w zapytaniu");
        }
        String withoutLiterals = STRING_LITERAL.matcher(text).replaceAll("0");
        if (withoutLiterals.contains("'")) {
            throw new IllegalArgumentException("Niedomknięty napis w zapytaniu");
        }
        if (withoutLiterals.contains(";")) {
            throw new IllegalArgumentException("Tylko jedno zapytanie (bez średników)");
        }
        if (withoutLiterals.contains("$")) {
            throw new IllegalArgumentException("Bez napisów w dolarach i parametrów ($)");
        }
        String lower = withoutLiterals.toLowerCase(Locale.ROOT);
        if (!(lower.startsWith("select") || lower.startsWith("with"))) {
            throw new IllegalArgumentException("Tylko SELECT (albo WITH … SELECT) na tabelach legacy");
        }
        var word = FORBIDDEN_WORDS.matcher(lower);
        if (word.find()) {
            throw new IllegalArgumentException("Tylko odczyt: słowo „" + word.group(1) + "” jest niedozwolone");
        }
        var function = FORBIDDEN_FUNCTIONS.matcher(lower);
        if (function.find()) {
            throw new IllegalArgumentException("Niedozwolona funkcja albo katalog systemowy: „" + function.group(1) + "”");
        }
        return "select * from (" + text + ") as zapytanie limit " + (MAX_ROWS + 1);
    }

    public Rows query(String sql) {
        String statementText = guarded(sql);
        try (Connection connection = dataSource.getConnection()) {
            boolean autoCommit = connection.getAutoCommit();
            boolean readOnly = connection.isReadOnly();
            connection.setAutoCommit(false);
            connection.setReadOnly(true);
            try (Statement statement = connection.createStatement()) {
                statement.execute("SET TRANSACTION READ ONLY");
                statement.execute("SET LOCAL statement_timeout = '" + TIMEOUT_SECONDS + "s'");
                statement.setQueryTimeout(TIMEOUT_SECONDS + 1);
                statement.setMaxRows(MAX_ROWS + 1);
                try (ResultSet result = statement.executeQuery(statementText)) {
                    return rowsOf(result);
                }
            } finally {
                connection.rollback();
                connection.setReadOnly(readOnly);
                connection.setAutoCommit(autoCommit);
            }
        } catch (SQLException e) {
            throw new IllegalArgumentException("Błąd zapytania: " + e.getMessage());
        }
    }

    private static Rows rowsOf(ResultSet result) throws SQLException {
        ResultSetMetaData meta = result.getMetaData();
        List<String> columns = new ArrayList<>();
        for (int i = 1; i <= meta.getColumnCount(); i++) {
            columns.add(meta.getColumnLabel(i));
        }
        List<List<Object>> rows = new ArrayList<>();
        boolean truncated = false;
        while (result.next()) {
            if (rows.size() == MAX_ROWS) {
                truncated = true;
                break;
            }
            List<Object> row = new ArrayList<>();
            for (int i = 1; i <= columns.size(); i++) {
                row.add(shown(result.getObject(i)));
            }
            rows.add(row);
        }
        return new Rows(columns, rows, truncated);
    }

    private static Object shown(Object value) {
        if (value == null || value instanceof Number || value instanceof Boolean) {
            return value;
        }
        String text = String.valueOf(value);
        return text.length() <= MAX_VALUE ? text : text.substring(0, MAX_VALUE) + "…";
    }

    static Map<String, Object> asMap(Rows rows) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("kolumny", rows.columns());
        result.put("wiersze", rows.rows());
        result.put("liczbaWierszy", rows.rows().size());
        if (rows.truncated()) {
            result.put("uwaga", "Ucięte do " + MAX_ROWS + " wierszy - zawęź zapytanie albo policz count(*)");
        }
        return result;
    }
}
