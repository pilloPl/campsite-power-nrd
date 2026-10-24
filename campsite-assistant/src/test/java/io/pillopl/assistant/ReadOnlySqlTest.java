package io.pillopl.assistant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReadOnlySqlTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "select id, name from tbl_group where typename = 'SITE'",
            "SELECT count(*) FROM camping_card;",
            "with recursive t as (select id, parent_id from tbl_group where id = 1 union all "
                    + "select g.id, g.parent_id from tbl_group g join t on g.parent_id = t.id) select * from t",
            "select * from camping_card where partner_sync_state = 'DELETE'",
            "select name from tbl_group where name = 'it''s; update'",
            "select upload_date, create_date from camping_card"
    })
    void letsThroughOneReadOnlyQueryWithTheRowLimit(String sql) {
        assertThat(ReadOnlySql.guarded(sql)).startsWith("select * from (").endsWith("limit " + (ReadOnlySql.MAX_ROWS + 1));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "update tbl_group set name = 'x'",
            "delete from camping_card",
            "insert into tbl_group values (1)",
            "drop table tbl_group",
            "select 1; delete from tbl_group",
            "select * into kopia from tbl_group",
            "select * from tbl_group for update",
            "with x as (delete from guest returning *) select * from x",
            "select pg_sleep(10)",
            "select * from pg_shadow",
            "select set_config('a', 'b', false)",
            "select current_setting('server_version')",
            "select nextval('group_id_seq')",
            "select 1 -- komentarz",
            "select /* x */ 1",
            "select $$ x $$",
            "copy tbl_group to stdout",
            "explain analyze select 1",
            "select * from dblink('x', 'y')",
            ""
    })
    void refusesAnythingElse(String sql) {
        assertThatThrownBy(() -> ReadOnlySql.guarded(sql)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void explainsTheRefusalInPolish() {
        assertThatThrownBy(() -> ReadOnlySql.guarded("update tbl_group set name = 'x'"))
                .hasMessageContaining("Tylko");
    }
}
