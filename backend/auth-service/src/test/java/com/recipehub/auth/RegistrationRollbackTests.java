package com.recipehub.auth;

import com.recipehub.auth.registration.RegisterRequest;
import com.recipehub.auth.registration.RegistrationService;
import com.recipehub.auth.token.RefreshToken;
import com.recipehub.auth.token.RefreshTokenRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Import({TestDatabaseConfig.class, TestJwtConfig.class, TestThrottleConfig.class})
@Tag("integration")
class RegistrationRollbackTests {

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private RefreshTokenRepository refreshTokenRepository;

    @BeforeEach
    void setUp() {
        jdbc.execute("TRUNCATE TABLE login_throttle_buckets, refresh_tokens, refresh_token_families, user_roles, users");
        given(refreshTokenRepository.saveAndFlush(any(RefreshToken.class)))
                .willThrow(new DataAccessResourceFailureException("forced failure"));
    }

    @Test
    void failureSavingRefreshTokenRollsBackUserRoleAndFamily() {
        RegisterRequest request = new RegisterRequest(
                "Rollback User",
                "rollback@example.com",
                "correct horse battery",
                null);

        assertThatThrownBy(() -> registrationService.register(request))
                .isInstanceOf(DataAccessResourceFailureException.class);

        assertThat(count("users")).isZero();
        assertThat(count("user_roles")).isZero();
        assertThat(count("refresh_token_families")).isZero();
        assertThat(count("refresh_tokens")).isZero();
    }

    private int count(String table) {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
        return count == null ? 0 : count;
    }
}
