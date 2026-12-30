package com.ottfinder.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ImportPreviewRequest(
        @NotBlank(message = "text is required")
        @Size(max = 20000, message = "text must be 20,000 characters or fewer")
        String text,
        boolean freeText,  // true = a message or paragraph, so titles are picked out with AI
        @Min(value = 0, message = "offset cannot be negative")
        int offset         // long lists are looked up one page at a time
) {}
