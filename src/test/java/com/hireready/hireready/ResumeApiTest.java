package com.hireready.hireready;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ResumeApiTest extends ApiTest {

    private static final byte[] RESUME = pdf("Jane Doe", "Java developer");

    @Test
    void uploadsReadsAndDeletesAResume() {
        String token = newUser();
        Response uploaded = upload(token, RESUME, false);
        assertThat(uploaded.status()).isEqualTo(200);
        assertThat(uploaded.json().get("content").asText()).contains("Java developer");

        String path = "/api/resumes/" + uploaded.json().get("id").asLong();
        assertThat(get(path, token).json().get("fileName").asText()).isEqualTo("resume.pdf");
        assertThat(delete(path, token).status()).isEqualTo(204);
        assertThat(get(path, token).status()).isEqualTo(404);
    }

    @Test
    void otherUsersCannotReachAResume() {
        long id = upload(newUser(), RESUME, false).json().get("id").asLong();
        String stranger = newUser();

        assertThat(get("/api/resumes/" + id, stranger).status()).isEqualTo(404);
        assertThat(delete("/api/resumes/" + id, stranger).status()).isEqualTo(404);
        assertThat(put("/api/resumes/setMain/" + id, stranger).status()).isEqualTo(404);
    }

    @Test
    void theNewestMainResumeReplacesTheOldOne() {
        String token = newUser();
        long first = upload(token, RESUME, true).json().get("id").asLong();
        long second = upload(token, RESUME, true).json().get("id").asLong();
        assertThat(mainResumes(token)).containsExactly(second);

        // the second call checks that choosing the current main resume again changes nothing
        assertThat(put("/api/resumes/setMain/" + first, token).status()).isEqualTo(200);
        assertThat(put("/api/resumes/setMain/" + first, token).status()).isEqualTo(200);
        assertThat(mainResumes(token)).containsExactly(first);
    }

    @Test
    void simultaneousMainUploadsLeaveOneMainResume() {
        String token = newUser();

        List<Integer> statuses = Collections.nCopies(8, token).parallelStream()
                .map(t -> upload(t, RESUME, true).status()).toList();

        assertThat(statuses).containsOnly(200);
        assertThat(mainResumes(token)).hasSize(1);
        assertThat(upload(token, RESUME, true).status()).isEqualTo(200);
    }

    @Test
    void explainsWhyAFileCannotBeUsed() {
        String token = newUser();

        Response notAPdf = upload(token, "not a pdf".getBytes(), false);
        assertThat(notAPdf.status()).isEqualTo(400);
        assertThat(notAPdf.body()).contains("couldn't read");

        Response noText = upload(token, pdf(), false);
        assertThat(noText.status()).isEqualTo(400);
        assertThat(noText.body()).contains("no readable text");

        String[] manyLines = Collections.nCopies(600, "x".repeat(100)).toArray(String[]::new);
        assertThat(upload(token, pdf(manyLines), false).status()).isEqualTo(400);
        assertThat(upload(token, new byte[5 * 1024 * 1024 + 1], false).status()).isEqualTo(413);
        assertThat(post("/api/resumes/upload", token, "{}").status()).isEqualTo(400);

        assertThat(get("/api/resumes/findAll", token).json()).isEmpty();
    }

    private List<Long> mainResumes(String token) {
        List<Long> ids = new ArrayList<>();
        get("/api/resumes/findAll", token).json().forEach(resume -> {
            if (resume.get("main").asBoolean()) {
                ids.add(resume.get("id").asLong());
            }
        });
        return ids;
    }
}
