package io.pillopl.demo;

import org.postgresql.PGConnection;
import org.postgresql.copy.CopyIn;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.zip.GZIPInputStream;

/**
 * The big dataset of the migration training (profile {@code duza-baza}): about 1500 groups, agreements, 1648
 * pedestals, 173 thousand camping cards and the house cards, with the odd layouts of a long-lived network
 * ({@code db/duza-baza/duza-baza.sql.gz}, rows with ids 600000000–899999999). Loaded once, in one transaction, after
 * Flyway, the demo seeder (it refers to their groups) and the acceptance seeder, before the Quartz scheduler; skipped
 * when its rows are there already. Its pedestals have the pedestal type 1000 ("ACME PEDESTALS P4", the first type
 * the acceptance seed creates); the loader creates that type when it is missing (e.g. without the acceptance seed). The script is a psql dump: {@code COPY … FROM STDIN} blocks go through the PostgreSQL copy API,
 * psql meta lines ({@code \set}) are skipped, the rest are plain statements.
 */
@Component
@Profile("duza-baza")
public class BigDatasetLoader implements SmartLifecycle {

    /**
     * After the demo seeder (phase 0) and the acceptance seeder (phase 1), before the Quartz scheduler.
     */
    static final int PHASE = 2;

    static final String PEDESTAL_TYPE = """
            INSERT INTO PEDESTAL_TYPE (ID, NAME, MANUFACTURER, LINK_VERSION, LOCAL_CARD_LIST, LOCAL_CARD_LIST_CAPACITY, MAX_SOCKETS)
            SELECT 1000, 'P4', 'ACME PEDESTALS', 'V1', TRUE, 250, 4
            WHERE NOT EXISTS (SELECT 1 FROM PEDESTAL_TYPE WHERE ID = 1000)""";

    static final String PEDESTAL_TYPE_SEQUENCE =
            "SELECT setval('pedestal_type_id_seq', GREATEST((SELECT max(ID) FROM PEDESTAL_TYPE), (SELECT last_value FROM pedestal_type_id_seq)))";

    static final String SCRIPT = "db/duza-baza/duza-baza.sql.gz";

    static final String LOADED = "SELECT EXISTS (SELECT 1 FROM TBL_GROUP WHERE ID BETWEEN 600000000 AND 899999999)";

    private static final Logger LOG = LoggerFactory.getLogger(BigDatasetLoader.class);

    private final DataSource dataSource;

    private volatile boolean running;

    public BigDatasetLoader(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void start() {
        running = true;
        long started = System.currentTimeMillis();
        try (Connection connection = dataSource.getConnection()) {
            if (loaded(connection)) {
                LOG.info("Big dataset: rows 600000000–899999999 are there already, kept");
                return;
            }
            Counts counts = load(connection, new ClassPathResource(SCRIPT).getInputStream());
            LOG.info("Big dataset: loaded in {} ms ({} statements, {} copied rows)", System.currentTimeMillis() - started,
                    counts.statements, counts.rows);
        } catch (SQLException e) {
            throw new BigDatasetNotLoaded(e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static boolean loaded(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(LOADED)) {
            return result.next() && result.getBoolean(1);
        }
    }

    record Counts(long statements, long rows) {
    }

    /**
     * Runs the script in one transaction; {@code BEGIN}/{@code COMMIT} of the script are the transaction of this
     * method, {@code ANALYZE} runs after the commit.
     */
    static Counts load(Connection connection, InputStream gzip) throws SQLException, IOException {
        boolean autoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        long statements = 0;
        long rows = 0;
        boolean analyze = false;
        PGConnection pg = connection.unwrap(PGConnection.class);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new GZIPInputStream(gzip), StandardCharsets.UTF_8));
             Statement statement = connection.createStatement()) {
            statement.execute(PEDESTAL_TYPE);
            statement.execute(PEDESTAL_TYPE_SEQUENCE);
            StringBuilder sql = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.strip();
                if (sql.isEmpty() && (trimmed.isEmpty() || trimmed.startsWith("--") || trimmed.startsWith("\\"))) {
                    continue;
                }
                if (sql.isEmpty() && trimmed.toUpperCase().startsWith("COPY ") && trimmed.toUpperCase().endsWith("FROM STDIN;")) {
                    rows += copy(pg, trimmed.substring(0, trimmed.length() - 1), reader);
                    continue;
                }
                sql.append(line).append('\n');
                if (!trimmed.endsWith(";")) {
                    continue;
                }
                String text = sql.toString().strip();
                sql.setLength(0);
                String upper = text.toUpperCase();
                if (upper.equals("BEGIN;") || upper.equals("COMMIT;")) {
                    continue;
                }
                if (upper.equals("ANALYZE;")) {
                    analyze = true;
                    continue;
                }
                statement.execute(text.substring(0, text.length() - 1));
                statements++;
            }
            connection.commit();
        } catch (SQLException | IOException | RuntimeException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(autoCommit);
        }
        if (analyze) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("ANALYZE");
            }
        }
        return new Counts(statements, rows);
    }

    /**
     * Streams the data lines of one COPY block (up to the {@code \.} line) into the database.
     */
    private static long copy(PGConnection pg, String copySql, BufferedReader reader) throws SQLException, IOException {
        CopyIn copyIn = pg.getCopyAPI().copyIn(copySql);
        try {
            String line;
            while ((line = reader.readLine()) != null && !line.equals("\\.")) {
                byte[] bytes = (line + "\n").getBytes(StandardCharsets.UTF_8);
                copyIn.writeToCopy(bytes, 0, bytes.length);
            }
            return copyIn.endCopy();
        } finally {
            if (copyIn.isActive()) {
                copyIn.cancelCopy();
            }
        }
    }

    @Override
    public void stop() {
        running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public int getPhase() {
        return PHASE;
    }

    /**
     * The script failed; nothing of it is in the database (one transaction).
     */
    public static class BigDatasetNotLoaded extends RuntimeException {

        BigDatasetNotLoaded(SQLException cause) {
            super("Big dataset not loaded: " + cause.getMessage(), cause);
        }
    }
}
