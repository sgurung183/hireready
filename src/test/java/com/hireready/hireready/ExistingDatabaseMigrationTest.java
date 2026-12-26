package com.hireready.hireready;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;

// Upgrades a database like the ones created before Flyway, with saved results and duplicate main resumes in it.
class ExistingDatabaseMigrationTest {

    @Test
    void keepsSavedResultsAndRepairsDuplicateMainResumes() throws Exception {
        try (EmbeddedPostgres postgres = EmbeddedPostgres.start()) {
            try (Connection connection = postgres.getPostgresDatabase().getConnection()) {
                ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/migration/V1__initial_schema.sql"));
            }
            JdbcTemplate jdbc = new JdbcTemplate(postgres.getPostgresDatabase());
            jdbc.update("""
                    insert into users (created_at, email, full_name, password, role, visa_status)
                    values (now(), 'a@example.com', 'A', 'x', 'USER', 'OPT')""");
            jdbc.update("""
                    insert into resume (content, created_at, is_main, user_id)
                    select 'text', now(), true, 1 from generate_series(1, 3)""");
            // how @Lob stored a result: the row holds the ids of two large objects
            jdbc.update("""
                    insert into optimization_results (created_at, job_description_text, match_score, optimized_text, resume_id)
                    values (now(), lo_from_bytea(0, convert_to('Job in Zürich', 'UTF8'))::text, 80,
                            lo_from_bytea(0, convert_to(E'Line one\\nLine two', 'UTF8'))::text, 1)""");
            // plain text, including digits that are not a large object id, must be left alone
            jdbc.update("""
                    insert into optimization_results (created_at, job_description_text, match_score, optimized_text, resume_id)
                    values (now(), '9999999999', 50, 'Plain text', 1)""");

            Flyway.configure().dataSource(postgres.getPostgresDatabase())
                    .baselineOnMigrate(true).baselineVersion("1").load().migrate();

            assertThat(jdbc.queryForList("select job_description_text from optimization_results order by id", String.class))
                    .containsExactly("Job in Zürich", "9999999999");
            assertThat(jdbc.queryForList("select optimized_text from optimization_results order by id", String.class))
                    .containsExactly("Line one\nLine two", "Plain text");
            assertThat(jdbc.queryForObject("select count(*) from pg_largeobject_metadata", Integer.class)).isZero();
            assertThat(jdbc.queryForList("select id from resume where is_main", Long.class)).containsExactly(3L);
        }
    }
}
