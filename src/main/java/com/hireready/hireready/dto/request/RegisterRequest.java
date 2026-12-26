package com.hireready.hireready.dto.request;

import com.hireready.hireready.entity.VisaStatus;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterRequest {

    @NotBlank
    @Size(max = 255)
    private String fullName;

    @NotBlank
    @Email
    @Size(max = 255)
    private String email;

    @NotBlank
    @Size(min = 8)
    private String password;

    @NotNull
    private VisaStatus visaStatus;

    //id, role and createdAt are set by the server not the client
}
