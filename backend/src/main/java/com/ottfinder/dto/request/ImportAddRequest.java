package com.ottfinder.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ImportAddRequest(
        @NotEmpty(message = "items is required")
        @Size(max = 100, message = "no more than 100 items at a time")
        List<@Valid Item> items
) {
    public record Item(
            @NotNull(message = "tmdbId is required") Integer tmdbId,
            @NotNull @Pattern(regexp = "movie|tv", message = "mediaType must be movie or tv") String mediaType
    ) {}
}
