package com.researchmind.api.model;

import java.util.List;
import java.util.Map;

public record DashboardResponse(
        List<ResearchSignal> researchSignals,
        List<Insight> gaps,
        List<Insight> contradictions,
        List<Insight> trends,
        List<ClaimConfidence> claimConfidence,
        Roadmap roadmap,
        Map<String, Double> domainMaturity
) {
}
