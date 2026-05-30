package com.researchmind.api.model;

import java.util.List;

public record PaperSummary(
        String paperId,
        String problem,
        String methodology,
        String results,
        String contributions,
        List<String> limitations,
        List<String> evidencePaperIds,
        double confidence,
        String generatedBy
) {
}
