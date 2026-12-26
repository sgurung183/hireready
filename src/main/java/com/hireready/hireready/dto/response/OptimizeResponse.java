package com.hireready.hireready.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class OptimizeResponse {
    private Long id;
    private String optimizedText;
    private double matchScore;
    // facts in optimizedText that are not in the original resume; ask the user to confirm or remove them
    private List<String> unverifiedClaims;
    // things the job asks for that the resume does not show
    private List<String> missingRequirements;
    private LocalDateTime createdAt;
}
