package com.researchmind.api.model;

import java.util.List;

public record Paper(
        String id,
        String title,
        List<String> authors,
        List<String> institutions,
        int year,
        String venue,
        String domain,
        int citations,
        String abstractText,
        List<String> methods,
        List<String> datasets,
        List<String> claims,
        List<String> references,
        String doi,
        String source,
        String externalUrl
) {
}
