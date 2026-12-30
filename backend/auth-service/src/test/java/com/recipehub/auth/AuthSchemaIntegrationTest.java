package com.recipehub.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.recipehub.auth.token.RefreshToken;
import com.recipehub.auth.token.RefreshTokenFamily;
import com.recipehub.auth.token.RefreshTokenFamilyRepository;
import com.recipehub.auth.token.RefreshTokenRepository;
import com.recipehub.auth.user.Role;
import com.recipehub.auth.user.User;
import com.recipehub.auth.user.UserRepository;
import com.recipehub.auth.user.UserRole;
import com.recipehub.auth.user.UserRoleRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Import({TestDatabaseConfig.class, TestJwtConfig.class, TestThrottleConfig.class})
@Tag("integration")
class AuthSchemaIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private RefreshTokenFamilyRepository familyRepository;

    @Autowired
    private RefreshTokenRepository tokenRepository;

    @BeforeEach
    void clearAuthData() {
        jdbc.execute("TRUNCATE TABLE login_throttle_buckets, refresh_tokens, refresh_token_families, user_roles, users");
    }

    @Test
    void migrationCreatesAuthTablesAndIndexes() {
        List<String> tables = jdbc.queryForList("""
                SELECT table_name
                FROM information_schema.tables
                WHERE table_schema = current_schema()
                  AND table_name IN ('users', 'user_roles',
                                     'refresh_token_families', 'refresh_tokens',
                                     'login_throttle_buckets')
                """, String.class);

        assertThat(tables).containsExactlyInAnyOrder(
                "users", "user_roles", "refresh_token_families", "refresh_tokens",
                "login_throttle_buckets");

        List<String> indexes = jdbc.queryForList("""
                SELECT indexname
                FROM pg_indexes
                WHERE schemaname = current_schema()
                  AND indexname IN ('uq_users_email',
                                    'idx_user_roles_role',
                                    'idx_refresh_token_families_user_id',
                                    'idx_refresh_token_families_expires_at',
                                    'uq_refresh_tokens_token_hash',
                                    'idx_refresh_tokens_family_id',
                                    'idx_refresh_tokens_expires_at',
                                    'idx_login_throttle_buckets_window_started_at')
                """, String.class);

        assertThat(indexes).containsExactlyInAnyOrder(
                "uq_users_email",
                "idx_user_roles_role",
                "idx_refresh_token_families_user_id",
                "idx_refresh_token_families_expires_at",
                "uq_refresh_tokens_token_hash",
                "idx_refresh_tokens_family_id",
                "idx_refresh_tokens_expires_at",
                "idx_login_throttle_buckets_window_started_at");
    }

    @Test
    void loginThrottleTableEnforcesBucketConstraints() {
        jdbc.update("""
                INSERT INTO login_throttle_buckets
                    (bucket_type, key_hash, window_started_at, failure_count)
                VALUES ('EMAIL', ?, now(), 1)
                """, "a".repeat(64));

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO login_throttle_buckets
                    (bucket_type, key_hash, window_started_at, failure_count)
                VALUES ('UNKNOWN', ?, now(), 1)
                """, "b".repeat(64)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_login_throttle_buckets_type");

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO login_throttle_buckets
                    (bucket_type, key_hash, window_started_at, failure_count)
                VALUES ('IP', 'not-a-hmac-hash', now(), 1)
                """))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_login_throttle_buckets_key_hash");

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO login_throttle_buckets
                    (bucket_type, key_hash, window_started_at, failure_count)
                VALUES ('IP', ?, now(), 0)
                """, "c".repeat(64)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_login_throttle_buckets_failure_count");
    }

    @Test
    void repositoriesPersistUserRoleFamilyAndToken() {
        User user = userRepository.saveAndFlush(
                new User("cook@example.com", "bcrypt-hash", "Test Cook", null));

        userRoleRepository.saveAndFlush(new UserRole(user, Role.ROLE_USER));

        RefreshTokenFamily family = familyRepository.saveAndFlush(
                new RefreshTokenFamily(user, Instant.now().plus(Duration.ofDays(30))));

        String tokenHash = "a".repeat(64);
        tokenRepository.saveAndFlush(
                new RefreshToken(family, tokenHash, Instant.now().plus(Duration.ofDays(7))));

        User stored = userRepository.findByEmail("cook@example.com").orElseThrow();
        assertThat(stored.getId()).isEqualTo(user.getId());
        assertThat(stored.isEnabled()).isTrue();
        assertThat(stored.getCreatedAt()).isNotNull();
        assertThat(stored.getUpdatedAt()).isEqualTo(stored.getCreatedAt());

        List<UserRole> roles = userRoleRepository.findByUser_Id(user.getId());
        assertThat(roles).singleElement()
                .satisfies(role -> assertThat(role.getId().getRole()).isEqualTo(Role.ROLE_USER));

        assertThat(familyRepository.findByUser_Id(user.getId()))
                .singleElement()
                .satisfies(storedFamily -> assertThat(storedFamily.getExpiresAt())
                        .isAfter(storedFamily.getCreatedAt()));

        RefreshToken token = tokenRepository.findByTokenHash(tokenHash).orElseThrow();
        assertThat(token.getTokenHash()).isEqualTo(tokenHash);
        assertThat(token.getRevokedAt()).isNull();
        assertThat(token.getReplacedById()).isNull();
    }

    @Test
    void duplicateEmailIsRejected() {
        insertUser("duplicate@example.com");
        UUID secondId = UUID.randomUUID();

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO users (id, email, password_hash, display_name)
                VALUES (?, ?, ?, ?)
                """, secondId, "duplicate@example.com", "hash", "Second User"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_users_email");
    }

    @Test
    void emailMustBeNormalized() {
        assertThatThrownBy(() -> insertUser("User@Example.com"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_users_email_normalized");
    }

    @Test
    void invalidRoleIsRejected() {
        UUID userId = insertUser("role@example.com");

        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO user_roles (user_id, role) VALUES (?, 'ROLE_OWNER')", userId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_user_roles_role");
    }

    @Test
    void familyExpiryMustBeAfterCreation() {
        UUID userId = insertUser("family@example.com");

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO refresh_token_families (id, user_id, created_at, expires_at)
                VALUES (?, ?, now(), now() - interval '1 second')
                """, UUID.randomUUID(), userId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_refresh_token_families_expiry");
    }

    @Test
    void tokenHashMustBeSha256HexAndUnique() {
        UUID userId = insertUser("token@example.com");
        UUID familyId = insertFamily(userId);
        UUID firstTokenId = UUID.randomUUID();
        String hash = "b".repeat(64);

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO refresh_tokens (id, family_id, token_hash, expires_at)
                VALUES (?, ?, 'not-a-sha256-hash', now() + interval '7 days')
                """, UUID.randomUUID(), familyId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_refresh_tokens_token_hash_format");

        jdbc.update("""
                INSERT INTO refresh_tokens (id, family_id, token_hash, expires_at)
                VALUES (?, ?, ?, now() + interval '7 days')
                """, firstTokenId, familyId, hash);

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO refresh_tokens (id, family_id, token_hash, expires_at)
                VALUES (?, ?, ?, now() + interval '7 days')
                """, UUID.randomUUID(), familyId, hash))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_refresh_tokens_token_hash");
    }

    @Test
    void tokenExpiryMustBeAfterCreation() {
        UUID userId = insertUser("expiry@example.com");
        UUID familyId = insertFamily(userId);

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO refresh_tokens (id, family_id, token_hash, created_at, expires_at)
                VALUES (?, ?, ?, now(), now() - interval '1 second')
                """, UUID.randomUUID(), familyId, "c".repeat(64)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_refresh_tokens_expiry");
    }

    @Test
    void tokenCannotReplaceItself() {
        UUID userId = insertUser("replacement@example.com");
        UUID familyId = insertFamily(userId);
        UUID tokenId = UUID.randomUUID();

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO refresh_tokens
                    (id, family_id, token_hash, expires_at, replaced_by_id)
                VALUES (?, ?, ?, now() + interval '7 days', ?)
                """, tokenId, familyId, "d".repeat(64), tokenId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_refresh_tokens_not_self_replacement");
    }

    @Test
    void replacementTokenMustExist() {
        UUID userId = insertUser("missing-replacement@example.com");
        UUID familyId = insertFamily(userId);

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO refresh_tokens
                    (id, family_id, token_hash, expires_at, replaced_by_id)
                VALUES (?, ?, ?, now() + interval '7 days', ?)
                """, UUID.randomUUID(), familyId, "1".repeat(64), UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_refresh_tokens_replaced_by");
    }

    @Test
    void deletingReplacementTokenClearsPredecessorReference() {
        UUID userId = insertUser("set-null@example.com");
        UUID familyId = insertFamily(userId);
        UUID predecessorId = UUID.randomUUID();
        UUID successorId = UUID.randomUUID();

        jdbc.update("""
                INSERT INTO refresh_tokens (id, family_id, token_hash, expires_at)
                VALUES (?, ?, ?, now() + interval '7 days')
                """, predecessorId, familyId, "2".repeat(64));
        jdbc.update("""
                INSERT INTO refresh_tokens (id, family_id, token_hash, expires_at)
                VALUES (?, ?, ?, now() + interval '7 days')
                """, successorId, familyId, "3".repeat(64));
        jdbc.update("UPDATE refresh_tokens SET replaced_by_id = ? WHERE id = ?",
                successorId, predecessorId);

        jdbc.update("DELETE FROM refresh_tokens WHERE id = ?", successorId);

        UUID replacedById = jdbc.queryForObject(
                "SELECT replaced_by_id FROM refresh_tokens WHERE id = ?",
                UUID.class, predecessorId);
        assertThat(replacedById).isNull();
    }

    @Test
    void deletingFamilyCascadesToTokens() {
        UUID userId = insertUser("family-cascade@example.com");
        UUID familyId = insertFamily(userId);
        jdbc.update("""
                INSERT INTO refresh_tokens (id, family_id, token_hash, expires_at)
                VALUES (?, ?, ?, now() + interval '7 days')
                """, UUID.randomUUID(), familyId, "4".repeat(64));

        jdbc.update("DELETE FROM refresh_token_families WHERE id = ?", familyId);

        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM refresh_tokens WHERE family_id = ?",
                Integer.class, familyId)).isZero();
    }

    @Test
    void deletingUserCascadesToRolesFamiliesAndTokens() {
        UUID userId = insertUser("cascade@example.com");
        jdbc.update("INSERT INTO user_roles (user_id, role) VALUES (?, 'ROLE_USER')", userId);
        UUID familyId = insertFamily(userId);
        UUID firstTokenId = UUID.randomUUID();
        UUID secondTokenId = UUID.randomUUID();

        jdbc.update("""
                INSERT INTO refresh_tokens (id, family_id, token_hash, expires_at)
                VALUES (?, ?, ?, now() + interval '7 days')
                """, firstTokenId, familyId, "e".repeat(64));
        jdbc.update("""
                INSERT INTO refresh_tokens
                    (id, family_id, token_hash, expires_at, replaced_by_id)
                VALUES (?, ?, ?, now() + interval '7 days', ?)
                """, secondTokenId, familyId, "f".repeat(64), firstTokenId);

        jdbc.update("DELETE FROM users WHERE id = ?", userId);

        assertThat(count("users")).isZero();
        assertThat(count("user_roles")).isZero();
        assertThat(count("refresh_token_families")).isZero();
        assertThat(count("refresh_tokens")).isZero();
    }

    private UUID insertUser(String email) {
        UUID userId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO users (id, email, password_hash, display_name)
                VALUES (?, ?, ?, ?)
                """, userId, email, "hash", "Test User");
        return userId;
    }

    private UUID insertFamily(UUID userId) {
        UUID familyId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO refresh_token_families (id, user_id, expires_at)
                VALUES (?, ?, now() + interval '30 days')
                """, familyId, userId);
        return familyId;
    }

    private int count(String table) {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
        return count == null ? 0 : count;
    }
}
