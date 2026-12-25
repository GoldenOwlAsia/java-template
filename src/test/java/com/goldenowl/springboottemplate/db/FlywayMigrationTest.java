package com.goldenowl.springboottemplate.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.goldenowl.springboottemplate.app.constant.ProfileConstant;
import com.goldenowl.springboottemplate.auth.utils.SecureTokenUtils;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Runs every Flyway migration on real PostgreSQL, then Hibernate {@code ddl-auto: validate}. The
 * rest of the suite uses H2 with Flyway off, so this is the only check that the SQL and the
 * entities agree.
 */
@SpringBootTest
@ActiveProfiles(ProfileConstant.TEST)
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(
    properties = {
      "spring.flyway.enabled=true",
      "spring.jpa.hibernate.ddl-auto=validate",
      "spring.datasource.driver-class-name=org.postgresql.Driver"
    })
class FlywayMigrationTest {

  @Container @ServiceConnection
  static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

  @Autowired private JdbcTemplate jdbcTemplate;

  @Autowired private DataSource dataSource;

  @Test
  void defaultAdminIsDisabledOutsideDev() {
    Boolean deleted =
        jdbcTemplate.queryForObject(
            "SELECT deleted FROM GO_USER WHERE id = 'user-admin-uuid'", Boolean.class);

    assertEquals(Boolean.TRUE, deleted);
  }

  @Test
  void activeEmailIsUniqueIgnoringCase() {
    insertUser("case-1", "casey1", "Casey@Example.com", false);

    assertThrows(
        DataIntegrityViolationException.class,
        () -> insertUser("case-2", "casey2", "casey@example.com", false));
  }

  @Test
  void softDeletedUserDoesNotBlockUsernameOrEmail() {
    insertUser("gone-1", "reused", "reused@example.com", true);

    insertUser("gone-2", "reused", "reused@example.com", false);
  }

  /** V11 hashes tokens already mailed, with the same hash the app computes for incoming ones. */
  @Test
  void v11_hashesLegacyVerificationTokensLikeTheApp() {
    String schema = "v11_legacy";
    flyway(schema, MigrationVersion.fromVersion("10")).migrate();
    jdbcTemplate.update(
        """
        INSERT INTO v11_legacy.GO_USER
            (id, username, email, name, status, deleted, current_verification_token)
        VALUES ('legacy-1', 'legacy', 'legacy@example.com', 'Test', 'PENDING', FALSE, 'raw-token')
        """);

    flyway(schema, MigrationVersion.LATEST).migrate();

    assertEquals(
        SecureTokenUtils.sha256Hex("raw-token"),
        jdbcTemplate.queryForObject(
            "SELECT verification_token_hash FROM v11_legacy.GO_USER WHERE id = 'legacy-1'",
            String.class));
  }

  private Flyway flyway(String schema, MigrationVersion target) {
    return Flyway.configure()
        .dataSource(dataSource)
        .schemas(schema)
        .locations("classpath:db/migration")
        .target(target)
        .load();
  }

  private void insertUser(String id, String username, String email, boolean deleted) {
    jdbcTemplate.update(
        """
        INSERT INTO GO_USER (id, username, email, name, status, deleted)
        VALUES (?, ?, ?, 'Test', 'ACTIVE', ?)
        """,
        id,
        username,
        email,
        deleted);
  }
}
