package com.researchmind.api.service;

import com.researchmind.api.model.DashboardResponse;
import com.researchmind.api.model.GraphResponse;
import com.researchmind.api.model.GraphEdge;
import com.researchmind.api.model.GraphNode;
import com.researchmind.api.model.ClaimConfidence;
import com.researchmind.api.model.Insight;
import com.researchmind.api.model.Paper;
import com.researchmind.api.model.PaperSummary;
import com.researchmind.api.model.ResearchSignal;
import com.researchmind.api.model.Roadmap;
import com.researchmind.api.model.RoadmapStep;
import com.researchmind.api.model.SearchResponse;
import com.researchmind.api.model.SearchResult;
import org.springframework.stereotype.Service;

import java.time.Year;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class ResearchService {
    private final ExternalResearchClient externalResearchClient;
    private final AiServiceClient aiServiceClient;
    private final Map<String, Paper> paperCache = new ConcurrentHashMap<>();

    public ResearchService(ExternalResearchClient externalResearchClient, AiServiceClient aiServiceClient) {
        this.externalResearchClient = externalResearchClient;
        this.aiServiceClient = aiServiceClient;
    }

    public SearchResponse search(String query) {
        String normalizedQuery = normalizeQuery(query);
        ResearchAggregationResult aggregation = externalResearchClient.search(normalizedQuery);
        List<Paper> papers = aggregation.papers();
        papers.forEach(paper -> {
            paperCache.put(paper.id(), paper);
            indexPaperIfPossible(paper);
        });

        List<SearchResult> results = papers.stream()
                .map(paper -> score(paper, normalizedQuery))
                .sorted(Comparator.comparing(SearchResult::relevance).reversed())
                .toList();

        return new SearchResponse(normalizedQuery, results, relatedConcepts(papers), aggregation.sources());
    }

    public GraphResponse graph(String topic) {
        List<Paper> papers = search(topic).results().stream().map(SearchResult::paper).toList();
        List<GraphNode> nodes = new ArrayList<>();
        List<GraphEdge> edges = new ArrayList<>();
        Map<String, GraphNode> uniqueNodes = new LinkedHashMap<>();

        for (Paper paper : papers.stream().limit(14).toList()) {
            putNode(uniqueNodes, new GraphNode(paper.id(), trim(paper.title(), 52), "Paper", influence(paper)));
            String domainId = "DOMAIN:" + slug(paper.domain());
            putNode(uniqueNodes, new GraphNode(domainId, paper.domain(), "Domain", 0.65));
            edges.add(new GraphEdge(paper.id(), domainId, "BELONGS_TO", 0.88));

            for (String author : paper.authors().stream().limit(3).toList()) {
                String authorId = "AUTHOR:" + slug(author);
                putNode(uniqueNodes, new GraphNode(authorId, author, "Author", 0.5));
                edges.add(new GraphEdge(authorId, paper.id(), "WROTE", 0.92));
            }

            for (String method : paper.methods().stream().limit(3).toList()) {
                String methodId = "METHOD:" + slug(method);
                putNode(uniqueNodes, new GraphNode(methodId, method, "Method", 0.58));
                edges.add(new GraphEdge(paper.id(), methodId, "USES", 0.62));
            }

            for (String reference : paper.references().stream().limit(3).toList()) {
                edges.add(new GraphEdge(paper.id(), reference, "CITES", 0.48));
            }
        }

        nodes.addAll(uniqueNodes.values());
        return new GraphResponse(nodes, edges);
    }

    public DashboardResponse dashboard(String topic) {
        List<Paper> papers = search(topic).results().stream().map(SearchResult::paper).toList();
        AiServiceClient.AiAnalysis analysis = aiServiceClient.analyzePapers(normalizeQuery(topic), papers);
        return new DashboardResponse(
                researchSignals(topic, papers, analysis),
                gaps(topic, papers, analysis),
                contradictions(papers, analysis),
                trends(papers),
                claimConfidence(topic, papers, analysis),
                roadmap(topic, papers),
                domainMaturity(papers)
        );
    }

    public Roadmap roadmap(String topic) {
        List<Paper> papers = search(topic).results().stream().map(SearchResult::paper).toList();
        return roadmap(topic, papers);
    }

    private SearchResult score(Paper paper, String query) {
        String haystack = String.join(" ",
                paper.title(),
                paper.domain(),
                paper.abstractText(),
                String.join(" ", paper.methods()),
                String.join(" ", paper.datasets()),
                String.join(" ", paper.claims())
        ).toLowerCase(Locale.ROOT);

        List<String> queryTerms = List.of(query.split("\\s+")).stream()
                .filter(term -> term.length() > 2)
                .distinct()
                .toList();
        List<String> matches = queryTerms.stream()
                .filter(haystack::contains)
                .toList();

        double score = 0.25;
        score += queryTerms.isEmpty() ? 0 : (matches.size() / (double) queryTerms.size()) * 0.45;
        if (!query.isBlank() && haystack.contains(query)) {
            score += 0.2;
        }
        score += Math.min(0.2, Math.log10(Math.max(1, paper.citations())) / 5.0);
        if (!paper.abstractText().isBlank()) {
            score += 0.08;
        }

        String explanation = matches.isEmpty()
                ? "Retrieved from external scholarly APIs and ranked by citation/context signals."
                : "Retrieved from external scholarly APIs and ranked because it matches " + String.join(", ", matches) + ".";

        return new SearchResult(paper, Math.min(0.99, score), explanation, matches.isEmpty() ? List.of(paper.domain()) : matches);
    }

    private List<ResearchSignal> researchSignals(String topic, List<Paper> papers) {
        AiServiceClient.AiAnalysis analysis = aiServiceClient.analyzePapers(normalizeQuery(topic), papers);
        return researchSignals(topic, papers, analysis);
    }

    private List<ResearchSignal> researchSignals(String topic, List<Paper> papers, AiServiceClient.AiAnalysis analysis) {
        List<ResearchSignal> signals = new ArrayList<>();
        signals.add(limitationSignal(topic, papers, analysis));
        signals.add(researchGapSignal(topic, papers, analysis));
        signals.add(contradictionSignal(papers, analysis));
        signals.add(confidenceSignal(topic, papers, analysis));
        signals.add(citationSignal(topic, papers));
        signals.add(trendSignal(topic, papers));
        signals.add(evolutionSignal(topic, papers, analysis));
        signals.add(crossDomainSignal(topic, papers));
        signals.add(authorInfluenceSignal(topic, papers));
        signals.add(institutionSignal(topic, papers));
        return signals;
    }

    private ResearchSignal limitationSignal(String topic, List<Paper> papers) {
        AiServiceClient.AiAnalysis analysis = aiServiceClient.analyzePapers(normalizeQuery(topic), papers);
        return limitationSignal(topic, papers, analysis);
    }

    private ResearchSignal limitationSignal(String topic, List<Paper> papers, AiServiceClient.AiAnalysis analysis) {
        String limitation = analysis.limitations().isEmpty() ? null : analysis.limitations().get(0);
        if (limitation == null || limitation.isBlank()) {
            return fallbackSignal(
                    "limitations",
                    "Limitation Signal",
                    "The retrieved papers do not expose enough limitation text to build a strong limitation signal.",
                    papers,
                    0.35,
                    "Limitation signals are derived from the ai-service analysis output."
            );
        }
        double confidence = Math.min(0.94, Math.max(0.3, analysis.confidenceScore()));
        return new ResearchSignal(
                "limitation-" + slug(limitation),
                "Limitation Signal",
                trim(limitation, 96),
                "The ai-service flagged this as a recurring limitation theme across the retrieved papers.",
                confidence,
                papers.stream().limit(6).map(Paper::id).toList(),
                "Generated from the Claude-backed paper analysis service."
        );
    }

    private ResearchSignal researchGapSignal(String topic, List<Paper> papers) {
        AiServiceClient.AiAnalysis analysis = aiServiceClient.analyzePapers(normalizeQuery(topic), papers);
        return researchGapSignal(topic, papers, analysis);
    }

    private ResearchSignal researchGapSignal(String topic, List<Paper> papers, AiServiceClient.AiAnalysis analysis) {
        List<Insight> gapInsights = gaps(topic, papers, analysis);
        Insight best = gapInsights.isEmpty() ? null : gapInsights.get(0);
        if (best == null) {
            return fallbackSignal(
                    "research-gap",
                    "Research Gap Signal",
                    "The retrieved papers do not expose enough open-challenge language to form a clear research gap signal.",
                    papers,
                    0.32,
                    "Research gap signals are inferred from the ai-service analysis output."
            );
        }
        return new ResearchSignal(
                best.id(),
                "Research Gap Signal",
                best.title(),
                best.summary(),
                best.confidence(),
                best.evidencePaperIds(),
                best.humanExplanation()
        );
    }

    private ResearchSignal contradictionSignal(List<Paper> papers) {
        AiServiceClient.AiAnalysis analysis = aiServiceClient.analyzePapers("research contradictions", papers);
        return contradictionSignal(papers, analysis);
    }

    private ResearchSignal contradictionSignal(List<Paper> papers, AiServiceClient.AiAnalysis analysis) {
        List<List<String>> contradictions = analysis.contradictions();
        if (contradictions.isEmpty()) {
            return fallbackSignal(
                    "contradiction",
                    "Contradiction Signal",
                    "No strong contradiction candidate was detected from the retrieved metadata.",
                    papers,
                    0.25,
                    "Contradictions are flagged by the ai-service analysis layer."
            );
        }
        List<String> firstPair = contradictions.get(0);
        String left = firstPair.isEmpty() ? "Conflicting finding A" : firstPair.get(0);
        String right = firstPair.size() < 2 ? "Conflicting finding B" : firstPair.get(1);
        return new ResearchSignal(
                "contradiction-" + slug(left + "-" + right),
                "Contradiction Signal",
                "Conflicting evidence detected",
                left + " vs " + right,
                Math.max(0.35, analysis.confidenceScore()),
                papers.stream().limit(2).map(Paper::id).toList(),
                "This contradiction summary was extracted from the ai-service analysis response."
        );
    }

    private ResearchSignal confidenceSignal(String topic, List<Paper> papers) {
        AiServiceClient.AiAnalysis analysis = aiServiceClient.analyzePapers(normalizeQuery(topic), papers);
        return confidenceSignal(topic, papers, analysis);
    }

    private ResearchSignal confidenceSignal(String topic, List<Paper> papers, AiServiceClient.AiAnalysis analysis) {
        double score = Math.max(0.15, Math.min(0.95, analysis.confidenceScore()));
        return new ResearchSignal(
                "confidence-" + slug(topic),
                "Confidence Signal",
                "Evidence strength for " + normalizeQuery(topic),
                "Confidence is estimated by the ai-service analysis layer.",
                score,
                papers.stream().limit(6).map(Paper::id).toList(),
                "Calculated from the Claude-backed paper analysis response."
        );
    }

    private ResearchSignal citationSignal(String topic, List<Paper> papers) {
        Paper top = papers.stream().max(Comparator.comparingInt(Paper::citations)).orElse(null);
        if (top == null) {
            return fallbackSignal(
                    "citation",
                    "Citation Signal",
                    "No citation metadata was available for the retrieved papers.",
                    papers,
                    0.2,
                    "Citation signals are based on citation counts returned by the connected research APIs."
            );
        }
        double confidence = Math.min(0.96, 0.35 + Math.log10(Math.max(1, top.citations())) / 2.0);
        return new ResearchSignal(
                "citation-" + top.id(),
                "Citation Signal",
                top.title(),
                "Top citation count: " + top.citations() + ". This paper is currently the most influential retrieved result.",
                confidence,
                List.of(top.id()),
                "Citation signals use citation counts as a proxy for influence within the retrieved topic set."
        );
    }

    private ResearchSignal trendSignal(String topic, List<Paper> papers) {
        int currentYear = Year.now().getValue();
        Map<Integer, Long> byYear = papers.stream()
                .filter(paper -> paper.year() > 0)
                .collect(Collectors.groupingBy(Paper::year, Collectors.counting()));
        long recent = byYear.entrySet().stream().filter(entry -> entry.getKey() >= currentYear - 3).mapToLong(Map.Entry::getValue).sum();
        double confidence = papers.isEmpty() ? 0.2 : Math.min(0.9, 0.35 + recent / (double) papers.size());
        String label = confidence > 0.7 ? "Rapidly growing topic" : "Mixed or mature research activity";
        return new ResearchSignal(
                "trend-" + slug(topic),
                "Trend Signal",
                label,
                recent + " of " + papers.size() + " retrieved papers were published in the last three years.",
                confidence,
                papers.stream().filter(paper -> paper.year() >= currentYear - 3).limit(6).map(Paper::id).toList(),
                "Trend signals are generated from publication years returned by external research APIs."
        );
    }

    private ResearchSignal evolutionSignal(String topic, List<Paper> papers) {
        AiServiceClient.AiAnalysis analysis = aiServiceClient.analyzePapers(normalizeQuery(topic), papers);
        return evolutionSignal(topic, papers, analysis);
    }

    private ResearchSignal evolutionSignal(String topic, List<Paper> papers, AiServiceClient.AiAnalysis analysis) {
        List<String> observedStages = analysis.evolution();
        if (observedStages.isEmpty()) {
            return fallbackSignal(
                    "evolution",
                    "Evolution Signal",
                    "No clear concept-evolution sequence was detected from the retrieved metadata.",
                    papers,
                    0.28,
                    "Evolution signals are derived from the ai-service analysis output."
            );
        }
        double confidence = Math.min(0.9, Math.max(0.3, analysis.confidenceScore()));
        return new ResearchSignal(
                "evolution-" + slug(topic),
                "Evolution Signal",
                String.join(" -> ", observedStages),
                "The retrieved papers show a progression across " + observedStages.size() + " methodological stages.",
                confidence,
                papers.stream().limit(6).map(Paper::id).toList(),
                "Evolution signals are produced by the Claude-backed paper analysis response."
        );
    }

    private ResearchSignal crossDomainSignal(String topic, List<Paper> papers) {
        Map<String, List<Paper>> byDomain = papers.stream().collect(Collectors.groupingBy(Paper::domain, LinkedHashMap::new, Collectors.toList()));
        String bestSharedMethod = null;
        List<String> bestDomains = List.of();
        List<String> evidencePaperIds = List.of();

        Map<String, Map<String, List<Paper>>> methodToDomains = new LinkedHashMap<>();
        for (Paper paper : papers) {
            for (String method : paper.methods()) {
                methodToDomains.computeIfAbsent(method, key -> new LinkedHashMap<>());
                methodToDomains.get(method).computeIfAbsent(paper.domain(), key -> new ArrayList<>()).add(paper);
            }
        }
        for (Map.Entry<String, Map<String, List<Paper>>> entry : methodToDomains.entrySet()) {
            if (entry.getValue().size() >= 2) {
                bestSharedMethod = entry.getKey();
                bestDomains = new ArrayList<>(entry.getValue().keySet());
                evidencePaperIds = entry.getValue().values().stream().flatMap(List::stream).limit(2).map(Paper::id).toList();
                break;
            }
        }

        if (bestSharedMethod == null) {
            if (byDomain.size() < 2) {
                return fallbackSignal(
                        "cross-domain",
                        "Cross-Domain Signal",
                        "The retrieved result set currently spans only one dominant domain.",
                        papers,
                        0.22,
                        "Cross-domain signals require more than one domain in the retrieved result set."
                );
            }
            List<String> domains = byDomain.keySet().stream().limit(2).toList();
            evidencePaperIds = byDomain.get(domains.get(0)).stream().limit(1).map(Paper::id).toList();
            evidencePaperIds = new ArrayList<>(evidencePaperIds);
            evidencePaperIds.addAll(byDomain.get(domains.get(1)).stream().limit(1).map(Paper::id).toList());
            return new ResearchSignal(
                    "cross-domain-" + slug(topic),
                    "Cross-Domain Signal",
                    "Cross-domain comparison opportunity",
                    "The retrieved papers span " + byDomain.size() + " domains, suggesting a transfer opportunity even without a strong shared-method match.",
                    0.4,
                    evidencePaperIds.stream().distinct().limit(6).toList(),
                    "Cross-domain signals look for shared methods across different research domains or, when unavailable, multiple adjacent domains that may transfer ideas."
            );
        }

        double confidence = Math.min(0.9, 0.45 + bestDomains.size() / 5.0);
        return new ResearchSignal(
                "cross-domain-" + slug(bestSharedMethod),
                "Cross-Domain Signal",
                bestSharedMethod,
                "The method appears across " + String.join(", ", bestDomains) + ", indicating a possible transfer path into adjacent domains.",
                confidence,
                evidencePaperIds,
                "Cross-domain signals identify methods that recur across different research domains and may transfer between problem spaces."
        );
    }

    private ResearchSignal authorInfluenceSignal(String topic, List<Paper> papers) {
        Map<String, Long> authorCounts = papers.stream()
                .flatMap(paper -> paper.authors().stream())
                .collect(Collectors.groupingBy(author -> author, LinkedHashMap::new, Collectors.counting()));
        if (authorCounts.isEmpty()) {
            return fallbackSignal(
                    "author",
                    "Author Influence Signal",
                    "No author metadata was available in the retrieved papers.",
                    papers,
                    0.2,
                    "Author influence signals require author names in the retrieved metadata."
            );
        }
        String topAuthor = authorCounts.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("Unknown author");
        long paperCount = papers.stream().filter(paper -> paper.authors().contains(topAuthor)).count();
        int citationSum = papers.stream().filter(paper -> paper.authors().contains(topAuthor)).mapToInt(Paper::citations).sum();
        double confidence = Math.min(0.92, 0.3 + (citationSum / Math.max(1.0, papers.size() * 200.0)));
        return new ResearchSignal(
                "author-" + slug(topAuthor),
                "Author Influence Signal",
                topAuthor,
                "Top researcher in this result set appears across " + paperCount + " papers with about " + citationSum + " combined citations.",
                confidence,
                papers.stream().filter(paper -> paper.authors().contains(topAuthor)).limit(6).map(Paper::id).toList(),
                "Author influence signals combine author frequency and citation footprint within the retrieved topic set."
        );
    }

    private ResearchSignal institutionSignal(String topic, List<Paper> papers) {
        Map<String, Long> institutionCounts = papers.stream()
                .flatMap(paper -> paper.institutions().stream())
                .collect(Collectors.groupingBy(institution -> institution, LinkedHashMap::new, Collectors.counting()));
        if (institutionCounts.isEmpty()) {
            return new ResearchSignal(
                    "institution-" + slug(topic),
                    "Institution Signal",
                    "Institution metadata is sparse",
                    "The connected sources did not return enough affiliation data to identify leading institutions reliably.",
                    0.2,
                    papers.stream().limit(5).map(Paper::id).toList(),
                    "Institution signals require affiliation metadata, which is only partially available from the connected research APIs."
            );
        }
        String topInstitution = institutionCounts.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("Unknown institution");
        long paperCount = papers.stream().filter(paper -> paper.institutions().contains(topInstitution)).count();
        int citationSum = papers.stream().filter(paper -> paper.institutions().contains(topInstitution)).mapToInt(Paper::citations).sum();
        double confidence = Math.min(0.92, 0.35 + citationSum / Math.max(1.0, papers.size() * 250.0));
        return new ResearchSignal(
                "institution-" + slug(topInstitution),
                "Institution Signal",
                topInstitution,
                "Leading institution in the retrieved set appears across " + paperCount + " papers with about " + citationSum + " combined citations.",
                confidence,
                papers.stream().filter(paper -> paper.institutions().contains(topInstitution)).limit(6).map(Paper::id).toList(),
                "Institution signals use affiliation metadata returned by OpenAlex and preserved through paper deduplication."
        );
    }

    private ResearchSignal fallbackSignal(String id, String type, String summary, List<Paper> papers, double confidence, String explanation) {
        return new ResearchSignal(
                id,
                type,
                type,
                summary,
                confidence,
                papers.stream().limit(5).map(Paper::id).toList(),
                explanation
        );
    }

    private boolean limitationMatches(String cluster, String text) {
        String lowerCluster = cluster.toLowerCase(Locale.ROOT);
        String lowerText = (text == null ? "" : text).toLowerCase(Locale.ROOT);
        return switch (lowerCluster) {
            case "scalability" -> lowerText.contains("scalab");
            case "privacy" -> lowerText.contains("privacy");
            case "data availability or quality" -> lowerText.contains("data");
            case "real-world validation" -> lowerText.contains("real") || lowerText.contains("deploy");
            case "security and risk" -> lowerText.contains("risk") || lowerText.contains("security");
            default -> containsAny(lowerText, "limit", "challenge", "future", "lack", "however", "risk", "scalab", "privacy");
        };
    }

    private String stageAwareText(Paper paper) {
        return String.join(" ", paper.title(), paper.domain(), paper.abstractText(), String.join(" ", paper.methods()), String.join(" ", paper.claims())).toLowerCase(Locale.ROOT);
    }

    public PaperSummary summarize(String paperId) {
        Paper paper = paper(paperId);
        List<String> limitationSentences = limitationSentences(List.of(paper));
        return new PaperSummary(
                paper.id(),
                firstNonBlank(firstSentence(paper.abstractText()), "The paper investigates " + paper.title() + "."),
                paper.methods().isEmpty()
                        ? "Method details were not available in the retrieved metadata."
                        : "The paper is connected to " + String.join(", ", paper.methods()) + ".",
                evidenceSentence(paper.abstractText(), List.of("result", "show", "find", "demonstrat")),
                "The contribution is inferred from the title, abstract, citation metadata, and concepts returned by external research APIs.",
                limitationSentences.isEmpty()
                        ? List.of("No explicit limitation sentence was available in the retrieved metadata.")
                        : limitationSentences,
                List.of(paper.id()),
                paper.abstractText().isBlank() ? 0.45 : 0.72,
                "ResearchMind metadata summarizer"
        );
    }

    public Paper paper(String paperId) {
        Paper cached = paperCache.get(paperId);
        if (cached != null) {
            return cached;
        }
        Paper fetched = externalResearchClient.fetchPaper(paperId);
        paperCache.put(fetched.id(), fetched);
        return fetched;
    }

    private void indexPaperIfPossible(Paper paper) {
        try {
            aiServiceClient.indexPaper(paper);
        } catch (RuntimeException ignored) {
            // Keep search resilient if the AI service is unavailable.
        }
    }

    private List<Insight> gaps(String topic, List<Paper> papers) {
        AiServiceClient.AiAnalysis analysis = aiServiceClient.analyzePapers(normalizeQuery(topic), papers);
        return gaps(topic, papers, analysis);
    }

    private List<Insight> gaps(String topic, List<Paper> papers, AiServiceClient.AiAnalysis analysis) {
        List<String> gapTexts = analysis.gaps();
        if (gapTexts.isEmpty()) {
            return List.of(new Insight(
                    "G-" + slug(topic),
                    "Research Gap",
                    "Insufficient limitation metadata for " + normalizeQuery(topic),
                    "The retrieved papers do not expose enough limitation or future-work text to generate a strong gap claim.",
                    0.42,
                    papers.stream().limit(5).map(Paper::id).toList(),
                    "ResearchMind needs more structured paper text before making a stronger claim."
            ));
        }
        return gapTexts.stream()
                .limit(3)
                .map(gap -> new Insight(
                        "G-" + slug(gap),
                        "Research Gap",
                        trim(gap, 96),
                        "The ai-service identified this as an unresolved opportunity from the retrieved papers.",
                        Math.min(0.88, Math.max(0.35, analysis.confidenceScore())),
                        papers.stream().limit(6).map(Paper::id).toList(),
                        "Generated from the Claude-backed paper analysis service."
                ))
                .toList();
    }

    private List<Insight> contradictions(List<Paper> papers) {
        AiServiceClient.AiAnalysis analysis = aiServiceClient.analyzePapers("research contradictions", papers);
        return contradictions(papers, analysis);
    }

    private List<Insight> contradictions(List<Paper> papers, AiServiceClient.AiAnalysis analysis) {
        List<List<String>> contradictions = analysis.contradictions();
        if (contradictions.isEmpty()) {
            return List.of();
        }
        return contradictions.stream()
                .limit(3)
                .map(pair -> new Insight(
                        "C-" + slug(String.join("-", pair)),
                        "Contradiction",
                        pair.isEmpty() ? "Conflicting evidence detected" : trim(pair.get(0), 96),
                        pair.size() > 1 ? trim(pair.get(1), 120) : "The ai-service flagged a contradiction.",
                        Math.max(0.35, analysis.confidenceScore()),
                        papers.stream().limit(2).map(Paper::id).toList(),
                        "Generated from the Claude-backed paper analysis response."
                ))
                .toList();
    }

    private List<Insight> trends(List<Paper> papers) {
        int currentYear = Year.now().getValue();
        Map<Integer, Long> byYear = papers.stream()
                .filter(paper -> paper.year() > 0)
                .collect(Collectors.groupingBy(Paper::year, Collectors.counting()));
        long recent = byYear.entrySet().stream().filter(entry -> entry.getKey() >= currentYear - 3).mapToLong(Map.Entry::getValue).sum();
        double confidence = papers.isEmpty() ? 0.2 : Math.min(0.9, 0.35 + recent / (double) papers.size());
        String label = confidence > 0.7 ? "Emerging or growing research activity" : "Mixed or mature research activity";
        return List.of(new Insight(
                "T-research-activity",
                "Trend",
                label,
                recent + " of " + papers.size() + " retrieved papers were published in the last three years.",
                confidence,
                papers.stream().limit(6).map(Paper::id).toList(),
                "Trend classification is generated from publication years returned by external research APIs."
        ));
    }

        private List<ClaimConfidence> claimConfidence(String topic, List<Paper> papers) {
        AiServiceClient.AiClaimConfidence response = aiServiceClient.claimConfidence(
            "Evidence strength for " + normalizeQuery(topic),
            papers.stream().limit(10).map(paper -> String.join("\n\n", paper.title(), paper.abstractText())).toList()
        );
        return List.of(new ClaimConfidence(
            response.claim(),
            response.confidence(),
            response.supportingEvidence().size(),
            response.contradictingEvidence().size(),
            response.humanExplanation(),
            papers.stream().limit(Math.max(1, response.supportingEvidence().size())).map(Paper::id).toList(),
            papers.stream().skip(Math.max(0, papers.size() - Math.max(1, response.contradictingEvidence().size()))).limit(Math.max(1, response.contradictingEvidence().size())).map(Paper::id).toList()
        ));
    }

    private Roadmap roadmap(String topic, List<Paper> papers) {
        List<String> topPaperIds = papers.stream()
                .sorted(Comparator.comparing(Paper::citations).reversed())
                .limit(5)
                .map(Paper::id)
                .toList();
        return new Roadmap(
                normalizeQuery(topic),
                "Adaptive roadmap generated from retrieved papers",
                List.of(
                        new RoadmapStep(1, "Foundational Papers", "Start with the most cited and oldest relevant papers.", topPaperIds),
                        new RoadmapStep(2, "Core Concepts", "Review repeated concepts, domains, and methods from the search results.", papers.stream().limit(5).map(Paper::id).toList()),
                        new RoadmapStep(3, "Current Challenges", "Inspect papers with limitation, challenge, and future-work signals.", papers.stream().filter(paper -> containsAny(paper.abstractText(), "limit", "challenge", "future")).limit(5).map(Paper::id).toList()),
                        new RoadmapStep(4, "Open Research Problems", "Use recurring limitations and contradiction candidates to form research questions.", papers.stream().limit(5).map(Paper::id).toList())
                )
        );
    }

    private Map<String, Double> domainMaturity(List<Paper> papers) {
        Map<String, List<Paper>> byDomain = papers.stream().collect(Collectors.groupingBy(Paper::domain));
        Map<String, Double> maturity = new LinkedHashMap<>();
        byDomain.entrySet().stream()
                .sorted(Map.Entry.<String, List<Paper>>comparingByKey())
                .forEach(entry -> {
                    double citationScore = entry.getValue().stream().mapToInt(Paper::citations).average().orElse(0) / 500.0;
                    double volumeScore = entry.getValue().size() / 10.0;
                    maturity.put(entry.getKey(), Math.min(0.95, 0.2 + citationScore + volumeScore));
                });
        return maturity;
    }

    private Map<String, Long> limitationClusters(List<Paper> papers) {
        return limitationSentences(papers).stream()
                .map(this::clusterLimitation)
                .collect(Collectors.groupingBy(value -> value, LinkedHashMap::new, Collectors.counting()));
    }

    private List<String> limitationSentences(List<Paper> papers) {
        return papers.stream()
                .flatMap(paper -> List.of(paper.abstractText().split("(?<=[.!?])\\s+")).stream())
                .map(String::trim)
                .filter(sentence -> containsAny(sentence, "limit", "challenge", "future", "lack", "however", "risk", "scalab", "privacy"))
                .limit(20)
                .toList();
    }

    private String clusterLimitation(String sentence) {
        String lower = sentence.toLowerCase(Locale.ROOT);
        if (lower.contains("scalab")) {
            return "Scalability";
        }
        if (lower.contains("privacy")) {
            return "Privacy";
        }
        if (lower.contains("data")) {
            return "Data availability or quality";
        }
        if (lower.contains("real") || lower.contains("deploy")) {
            return "Real-world validation";
        }
        if (lower.contains("risk") || lower.contains("security")) {
            return "Security and risk";
        }
        return trim(sentence, 72);
    }

    private String evidenceSentence(String text, List<String> cues) {
        return List.of((text == null ? "" : text).split("(?<=[.!?])\\s+")).stream()
                .filter(sentence -> containsAny(sentence, cues.toArray(String[]::new)))
                .findFirst()
                .orElse("Result details were not available in the retrieved metadata.");
    }

    private List<String> relatedConcepts(List<Paper> papers) {
        return papers.stream()
                .flatMap(paper -> {
                    List<String> values = new ArrayList<>(paper.methods());
                    values.add(paper.domain());
                    return values.stream();
                })
                .filter(value -> value != null && !value.isBlank())
                .distinct()
                .limit(8)
                .toList();
    }

    private void putNode(Map<String, GraphNode> nodes, GraphNode node) {
        nodes.putIfAbsent(node.id(), node);
    }

    private double influence(Paper paper) {
        return Math.min(0.95, 0.35 + Math.log10(Math.max(1, paper.citations())) / 4.0);
    }

    private boolean containsAny(String text, String... needles) {
        String lower = text == null ? "" : text.toLowerCase(Locale.ROOT);
        for (String needle : needles) {
            if (lower.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private String normalizeQuery(String query) {
        return query == null || query.isBlank() ? "research intelligence" : query.trim();
    }

    private String firstSentence(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return value.trim().split("(?<=[.!?])\\s+")[0];
    }

    private String firstNonBlank(String left, String right) {
        return left == null || left.isBlank() ? right : left;
    }

    private String trim(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, Math.max(0, maxLength - 3)) + "...";
    }

    private String slug(String value) {
        return (value == null ? "unknown" : value)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
    }
}
