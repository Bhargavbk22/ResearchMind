package com.researchmind.api.model;

import java.util.List;

public record RoadmapStep(
        int order,
        String title,
        String objective,
        List<String> recommendedPaperIds
) {
}
