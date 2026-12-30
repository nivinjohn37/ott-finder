package com.ottfinder.dto.response;

public record ImportAddResult(Integer tmdbId, String mediaType, Status status) {
    public enum Status { ADDED, ALREADY_ADDED, LIMIT_REACHED, CONFLICT, FAILED }
}
