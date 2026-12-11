package com.modelarena.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ComparisonRequest(
        @NotBlank(message = "Enter a prompt before starting a comparison.")
        @Size(max = 12000, message = "Prompts must be 12,000 characters or fewer.")
        String prompt) {
}
