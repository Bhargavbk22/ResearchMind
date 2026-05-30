package com.researchmind.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "researchmind.ai-service")
public record ResearchAiServiceProperties(String baseUrl) {
}
