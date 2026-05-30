package com.researchmind.api.model;

import java.util.List;

public record ClaimConfidence(
        String claim,
        double score,
        int supportingPapers,
        int contradictingPapers,
        String explanation,
        List<String> supportingEvidence,
        List<String> contradictingEvidence
) {
}
