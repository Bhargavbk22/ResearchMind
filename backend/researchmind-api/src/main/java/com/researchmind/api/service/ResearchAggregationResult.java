package com.researchmind.api.service;

import com.researchmind.api.model.Paper;
import com.researchmind.api.model.SourceHealth;

import java.util.List;

public record ResearchAggregationResult(
        List<Paper> papers,
        List<SourceHealth> sources
) {
}
