package com.researchmind.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "researchmind.external")
public record ResearchApiProperties(
        int requestTimeoutSeconds,
        int pageSize,
        String contactEmail,
        OpenAlex openalex,
        SemanticScholar semanticScholar
) {
    public record OpenAlex(
            boolean enabled,
            String baseUrl
    ) {
    }

    public record SemanticScholar(
            boolean enabled,
            String baseUrl,
            String apiKey
    ) {
    }
}
