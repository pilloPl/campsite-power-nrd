package io.pillopl.demo;

import io.pillopl.test.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.zip.GZIPOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The big dataset script format (psql dump: meta lines, plain statements, COPY blocks) on a small script.
 */
@ActiveProfiles("integration-test")
class BigDatasetLoaderIntegrationTest extends IntegrationTest {

    private static final String SCRIPT = """
            -- a small big dataset
            \\set ON_ERROR_STOP on
            BEGIN;
            DELETE FROM TBL_GROUP
             WHERE ID BETWEEN 600000000 AND 899999999;
            COPY TBL_GROUP (ID, PARENT_ID, NAME, TYPENAME, DISPLAYNAME) FROM STDIN;
            600000001	\\N	TEST SITES	SITE	Test sites
            600000002	600000001	TEST CAMP	SITE	Test camp
            \\.
            UPDATE TBL_GROUP SET DISPLAYNAME = 'Test camp; renamed' WHERE ID = 600000002;
            COMMIT;
            ANALYZE;
            """;

    @Autowired DataSource dataSource;
    @Autowired JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM TBL_GROUP WHERE ID BETWEEN 600000000 AND 899999999 AND PARENT_ID IS NOT NULL");
        jdbcTemplate.update("DELETE FROM TBL_GROUP WHERE ID BETWEEN 600000000 AND 899999999");
    }

    @Test
    void loadsCopyBlocksAndStatementsAndKnowsItIsLoaded() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            assertThat(BigDatasetLoader.loaded(connection)).isFalse();

            BigDatasetLoader.Counts counts = BigDatasetLoader.load(connection, gzip(SCRIPT));

            assertThat(counts.rows()).isEqualTo(2);
            assertThat(counts.statements()).isEqualTo(2);
            assertThat(BigDatasetLoader.loaded(connection)).isTrue();
        }
        assertThat(jdbcTemplate.queryForObject("SELECT DISPLAYNAME FROM TBL_GROUP WHERE ID = 600000002", String.class))
                .isEqualTo("Test camp; renamed");
    }

    @Test
    void aFailingScriptLeavesNothing() throws Exception {
        String broken = SCRIPT.replace("UPDATE TBL_GROUP", "UPDATE NO_SUCH_TABLE");
        try (Connection connection = dataSource.getConnection()) {
            assertThatThrownBy(() -> BigDatasetLoader.load(connection, gzip(broken))).hasMessageContaining("no_such_table");

            assertThat(BigDatasetLoader.loaded(connection)).isFalse();
        }
    }

    private static InputStream gzip(String text) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(bytes)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
        return new ByteArrayInputStream(bytes.toByteArray());
    }
}
