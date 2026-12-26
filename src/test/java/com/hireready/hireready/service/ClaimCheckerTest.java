package com.hireready.hireready.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ClaimCheckerTest {

    private static final String RESUME = """
            Jane Doe
            jane@example.com
            Software Engineer, Acme Corp, Jan 2021 - Present
            - Built REST APIs with Java and Spring Boot, serving 1,200 users
            - Set up CI/CD with Jenkins
            Bachelor of Science, State University, 2020
            """;
    private static final String JOB = "Senior engineer wanted. You will use Kubernetes, AWS and Java. Terraform is a plus.";

    private final ClaimChecker checker = new ClaimChecker();

    private List<String> check(String rewritten) {
        return checker.findUnsupported(RESUME, rewritten, JOB);
    }

    @Test
    void acceptsAFaithfulRewrite() {
        assertThat(check("""
                **Jane Doe**
                jane@example.com

                ## Professional Summary
                Software engineer who builds Java and Spring Boot services.

                EXPERIENCE
                Software Engineer | Acme Corp | Jan 2021 - Present
                - Delivered Java REST API services for 1200 users. Automated releases with Jenkins CI.

                Education:
                Bachelor of Science, State University, 2020
                """)).isEmpty();
    }

    @Test
    void findsInventedNumbersAndDates() {
        assertThat(check("- Built REST APIs in Java for 5,000 users, cutting latency 40%")).containsExactly("5000", "40");
        assertThat(check("Software Engineer, Acme Corp, Jan 2018 - Present")).containsExactly("2018");
    }

    @Test
    void findsSkillsCopiedFromTheJob() {
        assertThat(check("- Deployed Java services with kubernetes and AWS")).containsExactly("kubernetes", "AWS");
    }

    @Test
    void findsInventedEmployersTitlesAndDegrees() {
        assertThat(check("Google, Software Engineer, Jan 2021")).containsExactly("Google");
        assertThat(check("Senior Software Engineer, Acme Corp")).containsExactly("Senior");
        assertThat(check("- Holds an MBA and is a certified engineer")).containsExactly("MBA", "certified");
    }
}
