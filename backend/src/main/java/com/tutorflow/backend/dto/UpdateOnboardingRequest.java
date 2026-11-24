package com.tutorflow.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateOnboardingRequest {

    @NotBlank(message = "Full name is mandatory")
    @Size(max = 120, message = "Full name is too long")
    private String fullName;

    @NotBlank(message = "Business name is mandatory")
    @Size(max = 160, message = "Business name is too long")
    private String businessName;

    @NotBlank(message = "Teaching category is mandatory")
    @Size(max = 120, message = "Teaching category is too long")
    private String teachingCategory;

    @Size(max = 64, message = "Time zone is too long")
    private String timezone;

    @Size(max = 32, message = "Locale is too long")
    private String locale;
}
