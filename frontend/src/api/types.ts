export type Paper = {
  id: string;
  title: string;
  authors: string[];
  institutions: string[];
  year: number;
  venue: string;
  domain: string;
  citations: number;
  abstractText: string;
  methods: string[];
  datasets: string[];
  claims: string[];
  references: string[];
  doi: string;
  source: string;
  externalUrl: string;
};

export type SearchResult = {
  paper: Paper;
  relevance: number;
  explanation: string;
  matchedConcepts: string[];
};

export type SearchResponse = {
  query: string;
  results: SearchResult[];
  relatedConcepts: string[];
  sources: SourceHealth[];
};

export type SourceHealth = {
  name: string;
  status: string;
  message: string;
};

export type PaperSummary = {
  paperId: string;
  problem: string;
  methodology: string;
  results: string;
  contributions: string;
  limitations: string[];
  evidencePaperIds: string[];
  confidence: number;
  generatedBy: string;
};

export type GraphNode = {
  id: string;
  label: string;
  type: string;
  influence: number;
};

export type GraphEdge = {
  source: string;
  target: string;
  relationship: string;
  strength: number;
};

export type GraphResponse = {
  nodes: GraphNode[];
  edges: GraphEdge[];
};

export type Insight = {
  id: string;
  type: string;
  title: string;
  summary: string;
  confidence: number;
  evidencePaperIds: string[];
  humanExplanation: string;
};

export type ResearchSignal = {
  id: string;
  type: string;
  title: string;
  summary: string;
  confidence: number;
  evidencePaperIds: string[];
  explanation: string;
};

export type ClaimConfidence = {
  claim: string;
  score: number;
  supportingPapers: number;
  contradictingPapers: number;
  explanation: string;
  supportingEvidence: string[];
  contradictingEvidence: string[];
};

export type RoadmapStep = {
  order: number;
  title: string;
  objective: string;
  recommendedPaperIds: string[];
};

export type Roadmap = {
  topic: string;
  learnerProfile: string;
  steps: RoadmapStep[];
};

export type DashboardResponse = {
  researchSignals: ResearchSignal[];
  gaps: Insight[];
  contradictions: Insight[];
  trends: Insight[];
  claimConfidence: ClaimConfidence[];
  roadmap: Roadmap;
  domainMaturity: Record<string, number>;
};
