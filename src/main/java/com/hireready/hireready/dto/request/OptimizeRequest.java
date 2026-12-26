package com.hireready.hireready.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data

public class OptimizeRequest {
    @NotBlank
    @Size(max = 20_000)
    private String jobDescriptionText;
}
