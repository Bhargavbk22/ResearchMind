package com.researchmind.api.model;

public record GraphEdge(
        String source,
        String target,
        String relationship,
        double strength
) {
}
