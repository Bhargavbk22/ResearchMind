package com.researchmind.api.model;

import java.util.List;

public record Roadmap(
        String topic,
        String learnerProfile,
        List<RoadmapStep> steps
) {
}
