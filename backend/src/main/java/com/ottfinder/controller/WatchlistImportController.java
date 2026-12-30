package com.ottfinder.controller;

import com.ottfinder.dto.request.ImportAddRequest;
import com.ottfinder.dto.request.ImportPreviewRequest;
import com.ottfinder.dto.response.ApiResponse;
import com.ottfinder.security.FirebasePrincipal;
import com.ottfinder.service.WatchlistImportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/watchlist/import")
@RequiredArgsConstructor
public class WatchlistImportController {

    private final WatchlistImportService importService;

    @PostMapping("/preview")
    public ResponseEntity<ApiResponse<?>> preview(
            @Valid @RequestBody ImportPreviewRequest request,
            Authentication auth) {
        FirebasePrincipal principal = principal(auth);
        try {
            return ResponseEntity.ok(ApiResponse.success(
                    importService.preview(
                            principal, request.text(), request.freeText(), request.offset())));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("VALIDATION_ERROR", ex.getMessage()));
        }
    }

    @PostMapping
    public ResponseEntity<ApiResponse<?>> add(
            @Valid @RequestBody ImportAddRequest request,
            Authentication auth) {
        return ResponseEntity.ok(ApiResponse.success(
                importService.add(principal(auth), request.items())));
    }

    private FirebasePrincipal principal(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof FirebasePrincipal p)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return p;
    }
}
