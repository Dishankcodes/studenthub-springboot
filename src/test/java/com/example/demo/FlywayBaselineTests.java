package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * The V1 migration must (a) build a schema that matches the entities exactly, so a
 * brand-new database works, and (b) never run against an existing database, which
 * is only marked as version 1.
 */
@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:flyway-fresh;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER,VALUE",
		"spring.flyway.enabled=true",
		// Hibernate only checks; the schema comes entirely from V1
		"spring.jpa.hibernate.ddl-auto=validate" })
class FlywayBaselineTests {

	private static final String URL = "jdbc:h2:mem:%s;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER,VALUE";

	private static Flyway flyway(String db) {
		return Flyway.configure().dataSource(URL.formatted(db), "sa", "").baselineOnMigrate(true)
				.baselineVersion("1").load();
	}

	@Test
	void freshDatabaseIsBuiltByV1AndMatchesTheEntities() {
		// The Spring context above only starts if Hibernate validation of the V1 schema passed.
		MigrateResult again = flyway("flyway-fresh").migrate();
		assertThat(again.migrationsExecuted).isZero(); // already applied at startup
		assertThat(flyway("flyway-fresh").info().current().getVersion().getVersion()).isEqualTo("1");
	}

	@Test
	void existingDatabaseIsOnlyBaselinedNotChanged() throws Exception {
		String url = URL.formatted("flyway-existing");
		try (Connection c = DriverManager.getConnection(url, "sa", ""); Statement st = c.createStatement()) {
			st.execute("create table student (studid int primary key, email varchar(255))");
		}

		MigrateResult result = flyway("flyway-existing").migrate();

		assertThat(result.migrationsExecuted).isZero();
		assertThat(flyway("flyway-existing").info().current().getType().name()).isEqualTo("BASELINE");
		try (Connection c = DriverManager.getConnection(url, "sa", "");
				var rs = c.getMetaData().getTables(null, null, "admin_audit_log", null)) {
			assertThat(rs.next()).as("V1 must not have run").isFalse();
		}
	}
}
