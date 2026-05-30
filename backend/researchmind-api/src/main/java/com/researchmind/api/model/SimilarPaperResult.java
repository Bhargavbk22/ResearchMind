package com.researchmind.api.model;

public record SimilarPaperResult(
        String paperId,
        double score,
        String title
) {
}
