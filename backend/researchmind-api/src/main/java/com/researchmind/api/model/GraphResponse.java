package com.researchmind.api.model;

import java.util.List;

public record GraphResponse(
        List<GraphNode> nodes,
        List<GraphEdge> edges
) {
}
