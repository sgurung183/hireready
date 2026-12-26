package com.hireready.hireready.service.llm;

import java.util.List;

public interface LlmProvider {

    // claimsToRemove: facts from an earlier attempt that are not in the resume. Empty on the first attempt.
    LlmResult optimize(String resumeContent, String jobDescription, List<String> claimsToRemove);
}
