package com.researchmind.api.model;

import java.util.List;

public record SearchResult(
        Paper paper,
        double relevance,
        String explanation,
        List<String> matchedConcepts
) {
}
