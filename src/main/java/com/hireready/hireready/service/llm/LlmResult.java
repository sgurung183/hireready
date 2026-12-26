package com.hireready.hireready.service.llm;

import java.util.List;

public record LlmResult(String optimizedText, double matchScore, List<String> missingRequirements) {
}
