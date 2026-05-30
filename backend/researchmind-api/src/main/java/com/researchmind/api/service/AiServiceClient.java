package com.researchmind.api.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.researchmind.api.config.ResearchAiServiceProperties;
import com.researchmind.api.model.Paper;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;

@Service
public class AiServiceClient {
    private final RestClient restClient;

    public AiServiceClient(ResearchAiServiceProperties properties, RestClient.Builder builder) {
        this.restClient = builder
                .baseUrl(properties.baseUrl())
                .build();
    }

    public AiAnalysis analyzePapers(String topic, List<Paper> papers) {
        AnalyzePapersRequest request = new AnalyzePapersRequest(
                topic,
                papers.stream().map(paper -> new PaperInput(paper.id(), paper.title(), paper.abstractText())).toList()
        );
        return post("/intelligence/analyze-papers", request, AiAnalysis.class);
    }

    public AiClaimConfidence claimConfidence(String claim, List<String> evidence) {
        return post("/intelligence/claim-confidence", new ClaimConfidenceRequest(claim, evidence), AiClaimConfidence.class);
    }

    public List<SimilarPaperHit> similarPapers(String query) {
        SimilarPapersResponse response = post("/semantic/similar", new SimilarPapersRequest(query), SimilarPapersResponse.class);
        return response == null ? List.of() : response.results();
    }

    public void indexPaper(Paper paper) {
        String text = String.join("\n\n", paper.title(), paper.abstractText());
        post("/semantic/embed", new SemanticEmbedRequest(paper.id(), paper.title(), text), SemanticEmbedResponse.class);
    }

    private <T> T post(String path, Object request, Class<T> responseType) {
        T response = restClient.post()
                .uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(responseType);
        if (response == null) {
            throw new IllegalStateException("AI service returned an empty response for " + path);
        }
        return response;
    }

    public record AnalyzePapersRequest(
            String topic,
            List<PaperInput> papers
    ) {
    }

    public record PaperInput(
            String id,
            String title,
            @JsonProperty("abstract") String abstractText
    ) {
    }

    public record AiAnalysis(
            List<String> gaps,
            List<List<String>> contradictions,
            List<String> limitations,
            @JsonProperty("confidence_score") double confidenceScore,
            List<String> evolution
    ) {
    }

    public record ClaimConfidenceRequest(
            String claim,
            List<String> evidence
    ) {
    }

    public record AiClaimConfidence(
            String claim,
            double confidence,
            @JsonProperty("supporting_evidence") List<String> supportingEvidence,
            @JsonProperty("contradicting_evidence") List<String> contradictingEvidence,
            @JsonProperty("human_explanation") String humanExplanation
    ) {
    }

    public record SimilarPapersRequest(
            String text
    ) {
    }

    public record SimilarPapersResponse(
            List<SimilarPaperHit> results
    ) {
    }

    public record SimilarPaperHit(
            @JsonProperty("paper_id") String paperId,
            double score,
            String title
    ) {
    }

    public record SemanticEmbedRequest(
            @JsonProperty("paperId") String paperId,
            String title,
            String text
    ) {
    }

    public record SemanticEmbedResponse(
            int dimensions,
            List<Double> embedding,
            boolean stored,
            String explanation
    ) {
    }
}
