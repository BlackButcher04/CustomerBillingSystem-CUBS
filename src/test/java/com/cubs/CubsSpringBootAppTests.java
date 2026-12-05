package com.cubs;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class CubsSpringBootAppTests {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Flyway flyway;

    @Test
    void flywayAppliesSchemaAndSeedData() {
        assertThat(flyway.info().applied().length).isGreaterThanOrEqualTo(2);

        Long tables = jdbc.queryForObject(
                "SELECT COUNT(*) FROM RDB$RELATIONS "
                        + "WHERE RDB$SYSTEM_FLAG = 0 AND RDB$VIEW_BLR IS NULL",
                Long.class);
        assertThat(tables).isNotNull().isGreaterThanOrEqualTo(20);

        Long users = jdbc.queryForObject("SELECT COUNT(*) FROM app_user", Long.class);
        assertThat(users).isNotNull().isGreaterThanOrEqualTo(1);

        Long templates = jdbc.queryForObject("SELECT COUNT(*) FROM report_template", Long.class);
        assertThat(templates).isNotNull().isGreaterThanOrEqualTo(4);
    }
}
