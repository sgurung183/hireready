package com.hireready.hireready;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

class OptimizeApiTest extends ApiTest {

    private static final Map<String, String> JOB = Map.of("jobDescriptionText", "We need a Java developer with Kubernetes.");

    private String token;
    private long resumeId;
    private String path;

    @BeforeEach
    void uploadResume() {
        GEMINI.reset();
        token = newUser();
        resumeId = upload(token, pdf("Jane Doe", "Java developer at Acme since 2021"), true).json().get("id").asLong();
        path = "/api/optimize/" + resumeId;
    }

    @Test
    void optimizesAndKeepsAReadableHistory() {
        GEMINI.willRewriteAs("Jane Doe\nJava developer, Acme, 2021", 70, "Kubernetes");
        GEMINI.willRewriteAs("Jane Doe\nAcme Java developer", 60);

        Response first = post(path, token, JOB);
        Response second = post(path, token, JOB);

        assertThat(first.status()).isEqualTo(200);
        assertThat(texts(first.json(), "missingRequirements")).containsExactly("Kubernetes");
        assertThat(texts(first.json(), "unverifiedClaims")).isEmpty();
        assertThat(GEMINI.paths).allMatch(p -> p.contains("gemini-3.5-flash-lite"));

        JsonNode history = get(path + "/history", token).json();
        assertThat(history).hasSize(2);
        assertThat(history.get(0).get("id")).isEqualTo(second.json().get("id"));
        assertThat(history.get(1).get("optimizedText").asText()).isEqualTo("Jane Doe\nJava developer, Acme, 2021");
        assertThat(texts(history.get(1), "missingRequirements")).containsExactly("Kubernetes");
    }

    @Test
    void otherUsersCannotOptimizeAResumeOrReadItsHistory() {
        String stranger = newUser();

        assertThat(get(path + "/history", stranger).status()).isEqualTo(404);
        assertThat(post(path, stranger, JOB).status()).isEqualTo(404);
        assertThat(GEMINI.requests).isEmpty();
    }

    @Test
    void aResumeWithResultsCanBeDeleted() {
        GEMINI.willRewriteAs("Java developer at Acme", 60);
        assertThat(post(path, token, JOB).status()).isEqualTo(200);

        assertThat(delete("/api/resumes/" + resumeId, token).status()).isEqualTo(204);
        assertThat(get(path + "/history", token).status()).isEqualTo(404);
    }

    @Test
    void asksTheAiToRemoveInventedClaims() {
        GEMINI.willRewriteAs("Java developer at Acme who runs Kubernetes", 95);
        GEMINI.willRewriteAs("Java developer at Acme", 60, "Kubernetes");

        JsonNode result = post(path, token, JOB).json();

        assertThat(result.get("optimizedText").asText()).isEqualTo("Java developer at Acme");
        assertThat(texts(result, "unverifiedClaims")).isEmpty();
        assertThat(GEMINI.requests).hasSize(2);
        assertThat(GEMINI.requests.get(1)).contains("- Kubernetes");
    }

    @Test
    void reportsClaimsTheAiDidNotRemove() {
        GEMINI.willRewriteAs("Java developer at Acme who runs Kubernetes, cutting costs 40%", 95);
        GEMINI.willRewriteAs("Java developer at Acme who runs Kubernetes", 95);

        JsonNode result = post(path, token, JOB).json();

        assertThat(texts(result, "unverifiedClaims")).containsExactly("Kubernetes");
        assertThat(texts(get(path + "/history", token).json().get(0), "unverifiedClaims")).containsExactly("Kubernetes");
    }

    @Test
    void aFailingAiGivesABadGatewayAndSavesNothing() {
        GEMINI.willFail();
        assertThat(post(path, token, JOB).status()).isEqualTo(502);
        GEMINI.willSay("this is not JSON");
        assertThat(post(path, token, JOB).status()).isEqualTo(502);
        GEMINI.willSay("{\"optimizedText\": \"\"}");
        assertThat(post(path, token, JOB).status()).isEqualTo(502);
        GEMINI.willRewriteSlowlyAs("too late", 50, 4_000); // the test timeout is 2 seconds
        assertThat(post(path, token, JOB).status()).isEqualTo(502);

        assertThat(get(path + "/history", token).json()).isEmpty();
    }

    @Test
    void slowAiCallsDoNotBlockOtherRequests() throws Exception {
        int calls = 15; // more than the 10 connections in the database pool
        try (ExecutorService pool = Executors.newFixedThreadPool(calls)) {
            List<Future<Response>> optimizing = new ArrayList<>();
            for (int i = 0; i < calls; i++) {
                GEMINI.willRewriteSlowlyAs("Java developer at Acme", 50, 1_500);
            }
            for (int i = 0; i < calls; i++) {
                optimizing.add(pool.submit(() -> post(path, token, JOB)));
            }
            Instant giveUp = Instant.now().plusSeconds(10);
            while (GEMINI.requests.size() < calls && Instant.now().isBefore(giveUp)) {
                Thread.sleep(10);
            }
            // with a connection held per call, only 10 of the 15 could reach the AI at once
            assertThat(GEMINI.requests).hasSize(calls);
            Instant start = Instant.now();
            assertThat(get("/api/resumes/findAll", token).status()).isEqualTo(200);
            assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofSeconds(1));
            for (Future<Response> response : optimizing) {
                assertThat(response.get().status()).isEqualTo(200);
            }
        }
    }

    @Test
    void rejectsMissingAndOversizedJobDescriptions() {
        assertThat(post(path, token, Map.of("jobDescriptionText", " ")).status()).isEqualTo(400);
        assertThat(post(path, token, Map.of("jobDescriptionText", "x".repeat(20_001))).status()).isEqualTo(400);
        assertThat(GEMINI.requests).isEmpty();
    }

    private static List<String> texts(JsonNode result, String field) {
        List<String> texts = new ArrayList<>();
        result.get(field).forEach(item -> texts.add(item.asText()));
        return texts;
    }
}
