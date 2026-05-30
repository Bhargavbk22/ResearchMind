package com.researchmind.api.controller;

import com.researchmind.api.model.DashboardResponse;
import com.researchmind.api.model.GraphResponse;
import com.researchmind.api.model.Paper;
import com.researchmind.api.model.PaperSummary;
import com.researchmind.api.model.SimilarPaperResult;
import com.researchmind.api.model.Roadmap;
import com.researchmind.api.model.SearchResponse;
import com.researchmind.api.service.AiServiceClient;
import com.researchmind.api.service.ResearchService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/research")
public class ResearchController {
    private final ResearchService researchService;
    private final AiServiceClient aiServiceClient;

    public ResearchController(ResearchService researchService, AiServiceClient aiServiceClient) {
        this.researchService = researchService;
        this.aiServiceClient = aiServiceClient;
    }

    @GetMapping("/search")
    SearchResponse search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String query
    ) {
        return researchService.search(query == null || query.isBlank() ? q : query);
    }

    @GetMapping("/papers/{paperId}/summary")
    PaperSummary paperSummary(@PathVariable String paperId) {
        return researchService.summarize(paperId);
    }

    @GetMapping("/papers/{paperId}")
    Paper paper(@PathVariable String paperId) {
        return researchService.paper(paperId);
    }

    @GetMapping("/graph")
    GraphResponse graph(@RequestParam(defaultValue = "") String topic) {
        return researchService.graph(topic);
    }

    @GetMapping("/similar")
    java.util.List<SimilarPaperResult> similar(@RequestParam("q") String query) {
        return aiServiceClient.similarPapers(query).stream()
                .map(hit -> new SimilarPaperResult(hit.paperId(), hit.score(), hit.title()))
                .toList();
    }

    @GetMapping("/dashboard")
    DashboardResponse dashboard(@RequestParam(defaultValue = "Smart Contract Security") String topic) {
        return researchService.dashboard(topic);
    }

    @GetMapping("/roadmap")
    Roadmap roadmap(@RequestParam(defaultValue = "") String topic) {
        return researchService.roadmap(topic);
    }
}
