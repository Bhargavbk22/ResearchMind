package com.researchmind.api.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.researchmind.api.config.ResearchApiProperties;
import com.researchmind.api.model.Paper;
import com.researchmind.api.model.SourceHealth;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.text.Normalizer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

@Service
public class ExternalResearchClient {
    private final ResearchApiProperties properties;
    private final RestClient restClient;

    public ExternalResearchClient(ResearchApiProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        int timeout = Math.toIntExact(Duration.ofSeconds(properties.requestTimeoutSeconds()).toMillis());
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);
        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .defaultHeader("User-Agent", userAgent())
                .build();
    }

    public ResearchAggregationResult search(String query) {
        List<Paper> papers = new ArrayList<>();
        List<SourceHealth> sources = new ArrayList<>();

        if (properties.openalex().enabled()) {
            try {
                List<Paper> openAlexPapers = searchOpenAlex(query);
                papers.addAll(openAlexPapers);
                sources.add(new SourceHealth("OpenAlex", "OK", "Retrieved " + openAlexPapers.size() + " works"));
            } catch (Exception exception) {
                sources.add(new SourceHealth("OpenAlex", "ERROR", exception.getMessage()));
            }
        }

        if (properties.semanticScholar().enabled()) {
            try {
                List<Paper> semanticScholarPapers = searchSemanticScholar(query);
                papers.addAll(semanticScholarPapers);
                sources.add(new SourceHealth("Semantic Scholar", "OK", "Retrieved " + semanticScholarPapers.size() + " papers"));
            } catch (Exception exception) {
                sources.add(new SourceHealth("Semantic Scholar", "ERROR", exception.getMessage()));
            }
        }

        return new ResearchAggregationResult(deduplicate(papers), sources);
    }

    public Paper fetchPaper(String paperId) {
        if (paperId == null || paperId.isBlank()) {
            throw new IllegalArgumentException("paperId is required");
        }
        if (paperId.startsWith("OA:")) {
            return fetchOpenAlexPaper(paperId.substring(3));
        }
        if (paperId.startsWith("S2:")) {
            return fetchSemanticScholarPaper(paperId.substring(3));
        }
        throw new IllegalArgumentException("Unsupported paper id format: " + paperId);
    }

    private List<Paper> searchOpenAlex(String query) {
        URI uri = RestClientUriBuilder.from(properties.openalex().baseUrl())
                .path("/works")
                .queryParam("search", query)
                .queryParam("per-page", String.valueOf(properties.pageSize()))
                .queryParam("select", "id,doi,display_name,publication_year,cited_by_count,authorships,abstract_inverted_index,concepts,referenced_works,primary_location")
                .queryParamIfPresent("mailto", blankToNull(properties.contactEmail()))
                .build();

        JsonNode root = restClient.get()
                .uri(uri)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(JsonNode.class);

        List<Paper> papers = new ArrayList<>();
        for (JsonNode work : root.path("results")) {
            Paper paper = parseOpenAlexWork(work);
            if (paper != null) {
                papers.add(paper);
            }
        }
        return papers;
    }

    private List<Paper> searchSemanticScholar(String query) {
        URI uri = RestClientUriBuilder.from(properties.semanticScholar().baseUrl())
                .path("/graph/v1/paper/search")
                .queryParam("query", query)
                .queryParam("limit", String.valueOf(properties.pageSize()))
                .queryParam("fields", "paperId,title,abstract,authors,year,citationCount,venue,externalIds,references")
                .build();

        RestClient.RequestHeadersSpec<?> request = restClient.get()
                .uri(uri)
                .accept(MediaType.APPLICATION_JSON);
        if (!properties.semanticScholar().apiKey().isBlank()) {
            request = request.header("x-api-key", properties.semanticScholar().apiKey());
        }

        JsonNode root = request.retrieve().body(JsonNode.class);
        List<Paper> papers = new ArrayList<>();
        for (JsonNode item : root.path("data")) {
            Paper paper = parseSemanticScholarPaper(item);
            if (paper != null) {
                papers.add(paper);
            }
        }
        return papers;
    }

    private Paper fetchOpenAlexPaper(String openAlexId) {
        URI uri = RestClientUriBuilder.from(properties.openalex().baseUrl())
                .path("/works/" + openAlexId)
                .queryParam("select", "id,doi,display_name,publication_year,cited_by_count,authorships,abstract_inverted_index,concepts,referenced_works,primary_location")
                .queryParamIfPresent("mailto", blankToNull(properties.contactEmail()))
                .build();

        JsonNode work = restClient.get()
                .uri(uri)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(JsonNode.class);
        Paper paper = parseOpenAlexWork(work);
        if (paper == null) {
            throw new IllegalArgumentException("OpenAlex paper not found: " + openAlexId);
        }
        return paper;
    }

    private Paper fetchSemanticScholarPaper(String paperId) {
        URI uri = RestClientUriBuilder.from(properties.semanticScholar().baseUrl())
                .path("/graph/v1/paper/" + paperId)
                .queryParam("fields", "paperId,title,abstract,authors,year,citationCount,venue,externalIds,references")
                .build();

        RestClient.RequestHeadersSpec<?> request = restClient.get()
                .uri(uri)
                .accept(MediaType.APPLICATION_JSON);
        if (!properties.semanticScholar().apiKey().isBlank()) {
            request = request.header("x-api-key", properties.semanticScholar().apiKey());
        }

        JsonNode item = request.retrieve().body(JsonNode.class);
        Paper paper = parseSemanticScholarPaper(item);
        if (paper == null) {
            throw new IllegalArgumentException("Semantic Scholar paper not found: " + paperId);
        }
        return paper;
    }

    private Paper parseOpenAlexWork(JsonNode work) {
        String openAlexId = text(work, "id");
        String title = text(work, "display_name");
        if (title.isBlank() || openAlexId.isBlank()) {
            return null;
        }
        List<String> authors = new ArrayList<>();
        List<String> institutions = new ArrayList<>();
        for (JsonNode authorship : work.path("authorships")) {
            String author = authorship.path("author").path("display_name").asText("");
            if (!author.isBlank()) {
                authors.add(author);
            }
            for (JsonNode institution : authorship.path("institutions")) {
                String institutionName = institution.path("display_name").asText("");
                if (!institutionName.isBlank() && !institutions.contains(institutionName)) {
                    institutions.add(institutionName);
                }
            }
        }

        List<String> concepts = new ArrayList<>();
        for (JsonNode concept : work.path("concepts")) {
            if (concepts.size() >= 4) {
                break;
            }
            String conceptName = concept.path("display_name").asText("");
            if (!conceptName.isBlank()) {
                concepts.add(conceptName);
            }
        }

        List<String> references = new ArrayList<>();
        for (JsonNode reference : work.path("referenced_works")) {
            String referenceId = reference.asText("");
            if (!referenceId.isBlank()) {
                references.add("OA:" + lastSegment(referenceId));
            }
        }

        String abstractText = reconstructAbstract(work.path("abstract_inverted_index"));
        return new Paper(
                "OA:" + lastSegment(openAlexId),
                title,
                authors,
                institutions,
                work.path("publication_year").asInt(0),
                work.path("primary_location").path("source").path("display_name").asText("Unknown venue"),
                concepts.isEmpty() ? "Unclassified" : concepts.get(0),
                work.path("cited_by_count").asInt(0),
                abstractText,
                concepts,
                List.of(),
                deriveClaims(title, abstractText),
                references,
                text(work, "doi"),
                "OpenAlex",
                openAlexId
        );
    }

    private Paper parseSemanticScholarPaper(JsonNode item) {
        String title = text(item, "title");
        String paperId = text(item, "paperId");
        if (title.isBlank() || paperId.isBlank()) {
            return null;
        }

        List<String> authors = new ArrayList<>();
        for (JsonNode author : item.path("authors")) {
            String name = text(author, "name");
            if (!name.isBlank()) {
                authors.add(name);
            }
        }

        List<String> references = new ArrayList<>();
        for (JsonNode reference : item.path("references")) {
            String referenceId = text(reference, "paperId");
            if (!referenceId.isBlank()) {
                references.add("S2:" + referenceId);
            }
        }

        String abstractText = text(item, "abstract");
        return new Paper(
                "S2:" + paperId,
                title,
                authors,
                List.of(),
                item.path("year").asInt(0),
                text(item, "venue").isBlank() ? "Unknown venue" : text(item, "venue"),
                inferDomain(title + " " + abstractText),
                item.path("citationCount").asInt(0),
                abstractText,
                inferConcepts(title + " " + abstractText),
                List.of(),
                deriveClaims(title, abstractText),
                references,
                item.path("externalIds").path("DOI").asText(""),
                "Semantic Scholar",
                "https://www.semanticscholar.org/paper/" + paperId
        );
    }

    private List<Paper> deduplicate(List<Paper> papers) {
        Map<String, Paper> byKey = new LinkedHashMap<>();
        papers.stream()
                .sorted(Comparator.comparing(Paper::citations).reversed())
                .forEach(paper -> byKey.merge(dedupKey(paper), paper, this::merge));
        return new ArrayList<>(byKey.values());
    }

    private Paper merge(Paper left, Paper right) {
        return new Paper(
                left.id(),
                firstNonBlank(left.title(), right.title()),
                left.authors().isEmpty() ? right.authors() : left.authors(),
            mergeLists(left.institutions(), right.institutions(), 8),
                left.year() == 0 ? right.year() : left.year(),
                firstNonBlank(left.venue(), right.venue()),
                firstNonBlank(left.domain(), right.domain()),
                Math.max(left.citations(), right.citations()),
                longer(left.abstractText(), right.abstractText()),
                mergeLists(left.methods(), right.methods(), 8),
                mergeLists(left.datasets(), right.datasets(), 8),
                mergeLists(left.claims(), right.claims(), 8),
                mergeLists(left.references(), right.references(), 40),
                firstNonBlank(left.doi(), right.doi()),
                mergeSource(left.source(), right.source()),
                firstNonBlank(left.externalUrl(), right.externalUrl())
        );
    }

    private String reconstructAbstract(JsonNode invertedIndex) {
        if (invertedIndex == null || invertedIndex.isMissingNode() || !invertedIndex.isObject()) {
            return "";
        }
        TreeMap<Integer, String> words = new TreeMap<>();
        invertedIndex.fields().forEachRemaining(entry -> {
            for (JsonNode position : entry.getValue()) {
                words.put(position.asInt(), entry.getKey());
            }
        });
        return String.join(" ", words.values());
    }

    private List<String> deriveClaims(String title, String abstractText) {
        String text = firstSentence(abstractText);
        if (text.isBlank()) {
            text = title;
        }
        return text.isBlank() ? List.of() : List.of(text);
    }

    private String inferDomain(String text) {
        List<String> concepts = inferConcepts(text);
        return concepts.isEmpty() ? "Unclassified" : concepts.get(0);
    }

    private List<String> inferConcepts(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        List<String> concepts = new ArrayList<>();
        addIfPresent(concepts, lower, "blockchain", "Blockchain");
        addIfPresent(concepts, lower, "smart contract", "Smart Contracts");
        addIfPresent(concepts, lower, "distributed ledger", "Distributed Ledger Systems");
        addIfPresent(concepts, lower, "decentralized finance", "Decentralized Finance");
        addIfPresent(concepts, lower, "tax", "Tax Compliance");
        addIfPresent(concepts, lower, "fraud", "Fraud Detection");
        addIfPresent(concepts, lower, "anomaly", "Anomaly Detection");
        addIfPresent(concepts, lower, "machine learning", "Machine Learning");
        addIfPresent(concepts, lower, "deep learning", "Deep Learning");
        addIfPresent(concepts, lower, "reinforcement learning", "Reinforcement Learning");
        addIfPresent(concepts, lower, "graph neural", "Graph Learning");
        addIfPresent(concepts, lower, "time series", "Time-Series Analysis");
        addIfPresent(concepts, lower, "nlp", "Natural Language Processing");
        addIfPresent(concepts, lower, "language model", "Language Models");
        addIfPresent(concepts, lower, "transformer", "Transformers");
        addIfPresent(concepts, lower, "computer vision", "Computer Vision");
        addIfPresent(concepts, lower, "image segmentation", "Medical Imaging");
        addIfPresent(concepts, lower, "speech", "Speech Processing");
        addIfPresent(concepts, lower, "signal processing", "Signal Processing");
        addIfPresent(concepts, lower, "robot", "Robotics");
        addIfPresent(concepts, lower, "autonomous", "Autonomous Systems");
        addIfPresent(concepts, lower, "iot", "Internet of Things");
        addIfPresent(concepts, lower, "edge computing", "Edge Computing");
        addIfPresent(concepts, lower, "cloud", "Cloud Computing");
        addIfPresent(concepts, lower, "distributed system", "Distributed Systems");
        addIfPresent(concepts, lower, "database", "Databases");
        addIfPresent(concepts, lower, "network", "Computer Networks");
        addIfPresent(concepts, lower, "wireless", "Wireless Systems");
        addIfPresent(concepts, lower, "cyber", "Cybersecurity");
        addIfPresent(concepts, lower, "security", "Security");
        addIfPresent(concepts, lower, "privacy", "Privacy");
        addIfPresent(concepts, lower, "health", "Healthcare AI");
        addIfPresent(concepts, lower, "clinical", "Clinical Research");
        addIfPresent(concepts, lower, "bioinformatics", "Bioinformatics");
        addIfPresent(concepts, lower, "genomic", "Genomics");
        addIfPresent(concepts, lower, "neuroscience", "Neuroscience");
        addIfPresent(concepts, lower, "chemistry", "Chemistry");
        addIfPresent(concepts, lower, "materials", "Materials Science");
        addIfPresent(concepts, lower, "physics", "Physics");
        addIfPresent(concepts, lower, "astronomy", "Astronomy");
        addIfPresent(concepts, lower, "geoscience", "Geoscience");
        addIfPresent(concepts, lower, "climate", "Climate Science");
        addIfPresent(concepts, lower, "environment", "Environmental Science");
        addIfPresent(concepts, lower, "energy", "Energy Systems");
        addIfPresent(concepts, lower, "sustainability", "Sustainability");
        addIfPresent(concepts, lower, "transport", "Transportation");
        addIfPresent(concepts, lower, "mobility", "Smart Mobility");
        addIfPresent(concepts, lower, "supply chain", "Supply Chain Management");
        addIfPresent(concepts, lower, "manufactur", "Manufacturing");
        addIfPresent(concepts, lower, "econom", "Economics");
        addIfPresent(concepts, lower, "finance", "Finance");
        addIfPresent(concepts, lower, "legal", "Legal Technology");
        addIfPresent(concepts, lower, "policy", "Public Policy");
        addIfPresent(concepts, lower, "govern", "Governance");
        addIfPresent(concepts, lower, "education", "Education Technology");
        addIfPresent(concepts, lower, "agricult", "Agritech");
        addIfPresent(concepts, lower, "social media", "Social Computing");
        addIfPresent(concepts, lower, "recommender", "Recommendation Systems");
        addIfPresent(concepts, lower, "hci", "Human-Computer Interaction");
        addIfPresent(concepts, lower, "accessibility", "Accessibility");
        addIfPresent(concepts, lower, "optimization", "Optimization");
        addIfPresent(concepts, lower, "operations research", "Operations Research");
        return concepts.isEmpty() ? List.of("Research") : concepts;
    }

    private void addIfPresent(List<String> concepts, String text, String needle, String concept) {
        if (text.contains(needle) && !concepts.contains(concept)) {
            concepts.add(concept);
        }
    }

    private String dedupKey(Paper paper) {
        if (paper.doi() != null && !paper.doi().isBlank()) {
            return paper.doi().toLowerCase(Locale.ROOT);
        }
        return normalize(paper.title());
    }

    private String normalize(String value) {
        String normalized = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD);
        return normalized.replaceAll("\\p{M}", "")
                .replaceAll("[^a-zA-Z0-9 ]", "")
                .trim()
                .toLowerCase(Locale.ROOT);
    }

    private String firstSentence(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String[] parts = value.trim().split("(?<=[.!?])\\s+");
        return parts.length == 0 ? value.trim() : parts[0].trim();
    }

    private List<String> mergeLists(List<String> left, List<String> right, int limit) {
        List<String> merged = new ArrayList<>();
        for (String value : left) {
            if (!value.isBlank() && !merged.contains(value)) {
                merged.add(value);
            }
        }
        for (String value : right) {
            if (!value.isBlank() && !merged.contains(value)) {
                merged.add(value);
            }
        }
        return merged.stream().limit(limit).toList();
    }

    private String mergeSource(String left, String right) {
        if (left.equals(right)) {
            return left;
        }
        return left + " + " + right;
    }

    private String firstNonBlank(String left, String right) {
        return left == null || left.isBlank() ? right : left;
    }

    private String longer(String left, String right) {
        return (left == null ? "" : left).length() >= (right == null ? "" : right).length() ? left : right;
    }

    private String text(JsonNode node, String field) {
        return node.path(field).asText("");
    }

    private String lastSegment(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        int index = value.lastIndexOf('/');
        return index >= 0 ? value.substring(index + 1) : value;
    }

    private String userAgent() {
        String contact = properties.contactEmail() == null || properties.contactEmail().isBlank()
                ? "researchmind-local"
                : properties.contactEmail();
        return "ResearchMind/2.0 (" + contact + ")";
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
