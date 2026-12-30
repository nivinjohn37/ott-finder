package com.ottfinder.dto.response;

import java.util.List;

public record ImportPreviewItem(
        String input,
        String title,
        Double rating,
        Status status,
        List<Candidate> candidates
) {
    public enum Status { MATCHED, AMBIGUOUS, NOT_FOUND, LOOKUP_FAILED, SKIPPED }

    public record Candidate(
            Integer tmdbId,
            String mediaType,
            String title,
            String releaseDate,
            String posterUrl,
            boolean inWatchlist
    ) {}
}
