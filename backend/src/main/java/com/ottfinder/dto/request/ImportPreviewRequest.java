package com.ottfinder.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ImportPreviewRequest(
        @NotBlank(message = "text is required")
        @Size(max = 5000, message = "text must be 5,000 characters or fewer")
        String text,
        boolean freeText  // true = a message or paragraph, so titles are picked out with AI
) {}
