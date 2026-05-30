package com.researchmind.api.controller;

import com.researchmind.api.model.SearchResponse;
import com.researchmind.api.service.ResearchService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class SearchController {
    private final ResearchService researchService;

    public SearchController(ResearchService researchService) {
        this.researchService = researchService;
    }

    @GetMapping("/search")
    SearchResponse search(@RequestParam String query) {
        return researchService.search(query);
    }
}
