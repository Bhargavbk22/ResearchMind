package com.researchmind.api.model;

public record GraphNode(
        String id,
        String label,
        String type,
        double influence
) {
}
