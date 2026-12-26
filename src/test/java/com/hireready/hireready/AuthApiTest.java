package com.hireready.hireready;

import com.hireready.hireready.security.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthApiTest extends ApiTest {

    private static final String OLD_PUBLIC_SECRET = "hireready-super-secret-jwt-key-dev-only-2024";

    @Autowired
    private JdbcTemplate jdbc;

    private Response login(String email, String password) {
        return post("/api/auth/login", null, Map.of("email", email, "password", password));
    }

    @Test
    void registersAndLogsInWhateverTheEmailCase() {
        String email = uniqueEmail();
        assertThat(register(email.toUpperCase(), "password123").status()).isEqualTo(200);

        Response login = login(email, "password123");

        assertThat(login.status()).isEqualTo(200);
        assertThat(get("/api/resumes/findAll", login.json().get("token").asText()).status()).isEqualTo(200);
        assertThat(register(email, "password123").status()).isEqualTo(409);
    }

    @Test
    void accountsStoredWithCapitalLettersCanStillLogIn() {
        String email = uniqueEmail();
        register(email, "password123");
        String asTyped = "Old." + email;
        jdbc.update("update users set email = ? where email = ?", asTyped, email);

        assertThat(login(asTyped, "password123").status()).isEqualTo(200);
        assertThat(register(asTyped.toLowerCase(), "password123").status()).isEqualTo(409);
    }

    @Test
    void wrongPasswordAndUnknownEmailLookTheSame() {
        String email = uniqueEmail();
        register(email, "password123");

        Response wrongPassword = login(email, "wrong-password");

        assertThat(wrongPassword.status()).isEqualTo(401);
        assertThat(login(uniqueEmail(), "wrong-password")).isEqualTo(wrongPassword);
    }

    @Test
    void simultaneousRegistrationsCreateOneAccount() {
        String email = uniqueEmail();

        List<Integer> statuses = Collections.nCopies(6, email).parallelStream()
                .map(e -> register(e, "password123").status()).toList();

        assertThat(statuses).containsOnlyOnce(200).allMatch(status -> status == 200 || status == 409);
    }

    @Test
    void rejectsPasswordsThatAreTooShortOrTooLong() {
        assertThat(register(uniqueEmail(), "short").status()).isEqualTo(400);
        assertThat(register(uniqueEmail(), "p".repeat(72)).status()).isEqualTo(200);
        assertThat(register(uniqueEmail(), "p".repeat(73)).status()).isEqualTo(400);
        assertThat(register(uniqueEmail(), "é".repeat(40)).status()).isEqualTo(400);
    }

    @Test
    void rejectsMissingForgedExpiredAndOrphanedTokens() {
        String email = uniqueEmail();
        register(email, "password123");
        String forged = new JwtUtil("another-secret-that-is-long-enough-0123456789", 60_000).generateToken(email);
        String expired = new JwtUtil(JWT_SECRET, -1_000).generateToken(email);
        String forMissingUser = new JwtUtil(JWT_SECRET, 60_000).generateToken(uniqueEmail());

        for (String token : new String[]{null, "nonsense", forged, expired, forMissingUser}) {
            assertThat(get("/api/resumes/findAll", token).status()).isEqualTo(401);
        }
    }

    @Test
    void refusesToStartWithoutAPrivateSecret() {
        for (String secret : List.of("", "too-short", OLD_PUBLIC_SECRET)) {
            assertThatThrownBy(() -> new JwtUtil(secret, 60_000))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("JWT_SECRET");
        }
    }

    @Test
    void invalidRequestsGetAClientError() {
        assertThat(post("/api/auth/register", null, "{not json").status()).isEqualTo(400);
        assertThat(post("/api/auth/register", null, Map.of("fullName", "A", "email", uniqueEmail(),
                "password", "password123", "visaStatus", "GREEN_CARD")).status()).isEqualTo(400);
        assertThat(delete("/api/auth/login", null).status()).isEqualTo(405);
        String token = newUser();
        assertThat(get("/api/nothing-here", token).status()).isEqualTo(404);
        assertThat(get("/api/resumes/abc", token).status()).isEqualTo(400);
    }

    @Test
    void apiDocsLoadWithoutLoggingIn() {
        assertThat(get("/v3/api-docs", null).status()).isEqualTo(200);
        assertThat(get("/swagger-ui/index.html", null).status()).isEqualTo(200);
    }
}
