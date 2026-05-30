package com.researchmind.api.model;

import java.util.List;

public record SearchResponse(
        String query,
        List<SearchResult> results,
        List<String> relatedConcepts,
        List<SourceHealth> sources
) {
}
