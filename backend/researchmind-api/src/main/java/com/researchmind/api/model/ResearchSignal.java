package com.researchmind.api.model;

import java.util.List;

public record ResearchSignal(
        String id,
        String type,
        String title,
        String summary,
        double confidence,
        List<String> evidencePaperIds,
        String explanation
) {
}