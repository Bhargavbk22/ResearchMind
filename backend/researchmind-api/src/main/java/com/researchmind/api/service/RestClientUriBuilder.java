package com.researchmind.api.service;

import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

final class RestClientUriBuilder {
    private final UriComponentsBuilder builder;

    private RestClientUriBuilder(String baseUrl) {
        this.builder = UriComponentsBuilder.fromHttpUrl(baseUrl);
    }

    static RestClientUriBuilder from(String baseUrl) {
        return new RestClientUriBuilder(baseUrl);
    }

    RestClientUriBuilder path(String path) {
        builder.path(path);
        return this;
    }

    RestClientUriBuilder queryParam(String name, String value) {
        builder.queryParam(name, value);
        return this;
    }

    RestClientUriBuilder queryParamIfPresent(String name, String value) {
        if (value != null && !value.isBlank()) {
            builder.queryParam(name, value);
        }
        return this;
    }

    URI build() {
        return builder.build().encode().toUri();
    }
}
