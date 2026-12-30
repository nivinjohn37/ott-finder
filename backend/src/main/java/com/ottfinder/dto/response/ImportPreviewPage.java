package com.ottfinder.dto.response;

import java.util.List;

/** @param nextOffset null when this is the last page */
public record ImportPreviewPage(List<ImportPreviewItem> items, Integer nextOffset, int total) {}
