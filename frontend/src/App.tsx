import {
  AccountTree,
  AutoAwesome,
  Close,
  FactCheck,
  LightMode,
  Insights,
  ManageSearch,
  OpenInNew,
  Psychology,
  DarkMode,
  Summarize,
  Timeline
} from '@mui/icons-material';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  CircularProgress,
  Container,
  Dialog,
  DialogContent,
  DialogTitle,
  Divider,
  Grid,
  IconButton,
  LinearProgress,
  Stack,
  Tab,
  Tabs,
  TextField,
  Typography
} from '@mui/material';
import { FormEvent, useEffect, useMemo, useState } from 'react';
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { KnowledgeGraph } from './components/KnowledgeGraph';
import { loadDashboard, loadGraph, loadPaperSummary, searchResearch } from './api/client';
import { loadPaper } from './api/client';
import type { DashboardResponse, GraphResponse, Paper, PaperSummary, SearchResponse } from './api/types';

const defaultQuery = '';

type AppProps = {
  mode: 'light' | 'dark';
  onToggleMode: () => void;
};

export default function App({ mode, onToggleMode }: AppProps) {
  const [query, setQuery] = useState(defaultQuery);
  const [activeQuery, setActiveQuery] = useState(defaultQuery);
  const [tab, setTab] = useState(0);
  const [search, setSearch] = useState<SearchResponse>();
  const [dashboard, setDashboard] = useState<DashboardResponse>();
  const [graph, setGraph] = useState<GraphResponse>();
  const [selectedPaper, setSelectedPaper] = useState<Paper>();
  const [summary, setSummary] = useState<PaperSummary>();
  const [summaryLoading, setSummaryLoading] = useState(false);
  const [citationMapOpen, setCitationMapOpen] = useState(false);
  const [citationLoadingId, setCitationLoadingId] = useState<string>();
  const [expandedSignalId, setExpandedSignalId] = useState<string>();
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string>();

  useEffect(() => {
    let cancelled = false;
    async function load() {
      setLoading(true);
      setError(undefined);
      try {
        const [searchPayload, dashboardPayload, graphPayload] = await Promise.all([
          searchResearch(activeQuery),
          loadDashboard(activeQuery),
          loadGraph()
        ]);
        if (!cancelled) {
          setSearch(searchPayload);
          setDashboard(dashboardPayload);
          setGraph(graphPayload);
        }
      } catch (err) {
        if (!cancelled) {
          setError(err instanceof Error ? err.message : 'Unable to load ResearchMind data');
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    }
    load();
    return () => {
      cancelled = true;
    };
  }, [activeQuery]);

  const maturityData = useMemo(
    () =>
      Object.entries(dashboard?.domainMaturity ?? {}).map(([name, value]) => ({
        name,
        maturity: Math.round(value * 100)
      })),
    [dashboard]
  );

  const whyHasntThisBeenSolved = useMemo(() => {
    const papers = search?.results.map((result) => result.paper) ?? [];
    if (!dashboard || papers.length === 0) {
      return undefined;
    }

    const paperText = papers.map((paper) => ({
      paper,
      text: `${paper.title} ${paper.abstractText} ${paper.methods.join(' ')} ${paper.datasets.join(' ')} ${paper.claims.join(' ')}`.toLowerCase()
    }));

    const countMatches = (keywords: string[]) =>
      paperText.filter(({ text }) => keywords.some((keyword) => text.includes(keyword)));

    const causeDefinitions = [
      {
        id: 'scalability',
        title: 'Scalability bottlenecks',
        keywords: ['scalab', 'throughput', 'volume', 'latency', 'load', 'scale'],
        detail: 'Many papers still point to system scale, throughput, or performance limits as a blocker.'
      },
      {
        id: 'regulatory',
        title: 'Regulatory inconsistency',
        keywords: ['regulat', 'jurisdiction', 'policy', 'law', 'cross-border', 'compliance'],
        detail: 'The evidence repeatedly mentions policy, jurisdiction, or compliance differences across settings.'
      },
      {
        id: 'privacy',
        title: 'Privacy versus transparency trade-off',
        keywords: ['privacy', 'transparent', 'confidential', 'anonym', 'zero-knowledge', 'zk'],
        detail: 'Papers often describe a tension between openness, traceability, and privacy protections.'
      },
      {
        id: 'deployment',
        title: 'Limited real-world deployment',
        keywords: ['simulation', 'prototype', 'real-world', 'deploy', 'pilot', 'field'],
        detail: 'A recurring pattern is that solutions are tested in simulation or prototype form rather than live environments.'
      },
      {
        id: 'contradiction',
        title: 'Conflicting findings',
        keywords: ['improve', 'increase', 'effective', 'however', 'limit', 'risk', 'challenge', 'decrease'],
        detail: 'The papers contain both optimistic and cautionary findings, which makes the problem harder to settle.'
      }
    ];

    const causes = causeDefinitions
      .map((cause) => {
        const matches = countMatches(cause.keywords);
        const evidencePaperIds = matches.map(({ paper }) => paper.id).slice(0, 8);
        const frequency = matches.length;
        const impactScore =
          cause.id === 'scalability' || cause.id === 'deployment'
            ? 3
            : cause.id === 'privacy' || cause.id === 'regulatory'
              ? 2
              : 1;
        return {
          ...cause,
          frequency,
          impactLabel: impactScore === 3 ? 'High' : impactScore === 2 ? 'Medium' : 'Low',
          impactScore,
          evidencePaperIds
        };
      })
      .sort((left, right) => right.frequency * right.impactScore - left.frequency * left.impactScore)
      .slice(0, 5);

    const evidencePaperIds = new Set<string>();
    causes.forEach((cause) => cause.evidencePaperIds.forEach((paperId) => evidencePaperIds.add(paperId)));

    const supportingPaperCount = papers.filter((paper) =>
      `${paper.title} ${paper.abstractText} ${paper.methods.join(' ')} ${paper.claims.join(' ')}`.toLowerCase().match(/improve|support|effective|show|increase/) 
    ).length;
    const contradictingPaperCount = papers.filter((paper) =>
      `${paper.title} ${paper.abstractText} ${paper.methods.join(' ')} ${paper.claims.join(' ')}`.toLowerCase().match(/however|limit|risk|challenge|decrease/) 
    ).length;

    const strongestCause = causes[0];
    const secondaryCause = causes[1];
    const tertiaryCause = causes[2];
    const pathForward = [strongestCause?.title, secondaryCause?.title, tertiaryCause?.title]
      .filter(Boolean)
      .map((causeTitle) => {
        if (causeTitle === 'Scalability bottlenecks') return 'build scalable architectures';
        if (causeTitle === 'Regulatory inconsistency') return 'design interoperable compliance rules';
        if (causeTitle === 'Privacy versus transparency trade-off') return 'use privacy-preserving techniques';
        if (causeTitle === 'Limited real-world deployment') return 'test in real-world deployments';
        return 'resolve conflicting evidence with stronger benchmarks';
      })
      .join(', ');

    return {
      gapTitle: dashboard.gaps[0]?.title ?? `Why ${query || 'this topic'} remains unsolved`,
      causes,
      evidenceCount: papers.length,
      supportingPaperCount,
      contradictingPaperCount,
      confidence: Math.min(0.95, 0.6 + evidencePaperIds.size / Math.max(1, papers.length) * 0.3),
      evidencePaperIds: Array.from(evidencePaperIds),
      pathForward: pathForward || 'focus on the strongest blockers identified in the evidence'
    };
  }, [dashboard, query, search]);

  function submitSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setActiveQuery(query.trim());
  }

  async function openPaperDetails(paper: Paper) {
    setSelectedPaper(paper);
    setSummary(undefined);
    setCitationMapOpen(false);
    setSummaryLoading(true);
    try {
      setSummary(await loadPaperSummary(paper.id));
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to load paper summary');
    } finally {
      setSummaryLoading(false);
    }
  }

  async function openCitedPaper(paperId: string) {
    setCitationLoadingId(paperId);
    try {
      try {
        const paper = await loadPaper(paperId);
        await openPaperDetails(paper);
        return;
      } catch {
        const citationSearch = await searchResearch(paperId);
        const matchedPaper = citationSearch.results.find(
          (result) =>
            result.paper.id === paperId ||
            result.paper.doi === paperId ||
            result.paper.externalUrl.includes(paperId.replace(/^OA:|^S2:/, ''))
        )?.paper;

        if (matchedPaper) {
          await openPaperDetails(matchedPaper);
          return;
        }

        throw new Error('Unable to resolve cited paper');
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to load cited paper');
    } finally {
      setCitationLoadingId(undefined);
    }
  }

  function signalDetails(signal: { id: string; type: string; confidence: number; evidencePaperIds: string[]; explanation: string }) {
    const detailedExplanationByType: Record<string, string> = {
      'Limitation Signal': 'This signal groups recurring limitations across the current papers, such as scalability, privacy, deployment, or cost constraints.',
      'Research Gap Signal': 'This signal highlights unresolved opportunities that keep appearing after limitations and future-work sections are compared.',
      'Contradiction Signal': 'This signal surfaces papers that point in different directions, so users can see where the literature is not aligned yet.',
      'Confidence Signal': 'This signal estimates how strong the evidence is by balancing supporting and contradicting papers.',
      'Citation Signal': 'This signal shows which paper appears most influential in the current result set based on citation counts.',
      'Trend Signal': 'This signal indicates whether the topic looks active, growing, or mature based on the current publication pattern.',
      'Evolution Signal': 'This signal shows how the idea has changed over time, from older approaches to newer ones.',
      'Cross-Domain Signal': 'This signal points to methods or ideas that may transfer from one field to another.',
      'Author Influence Signal': 'This signal highlights authors that appear frequently or carry more influence in the topic.',
      'Institution Signal': 'This signal highlights the organizations that are most active in the topic area.'
    };

    return detailedExplanationByType[signal.type] ?? signal.explanation;
  }

  function renderPaperLinks(paperIds: string[], fallback: string) {
    if (paperIds.length === 0) {
      return fallback;
    }

    return paperIds.map((paperId, index) => (
      <span key={paperId}>
        <Button
          variant="text"
          size="small"
          onClick={() => openCitedPaper(paperId)}
          sx={{ minWidth: 0, p: 0, textTransform: 'none', verticalAlign: 'baseline', fontSize: 'inherit', lineHeight: 'inherit' }}
        >
          {paperId}
        </Button>
        {index < paperIds.length - 1 ? ', ' : ''}
      </span>
    ));
  }

  return (
    <Box sx={{ minHeight: '100vh', bgcolor: 'background.default' }}>
      <Box component="header" sx={{ borderBottom: '1px solid #dde5e2', bgcolor: 'background.paper' }}>
        <Container maxWidth="xl" sx={{ py: 2 }}>
          <Stack direction={{ xs: 'column', md: 'row' }} spacing={2} alignItems={{ xs: 'flex-start', md: 'center' }} justifyContent="space-between">
            <Stack direction="row" spacing={1.5} alignItems="center">
              <Psychology color="primary" fontSize="large" />
              <Box>
                <Typography variant="h1">ResearchMind</Typography>
                <Typography color="text.secondary">Explainable research intelligence for human judgment</Typography>
              </Box>
            </Stack>
            <Stack direction="row" spacing={1} useFlexGap flexWrap="wrap">
              <Chip icon={<FactCheck />} label="Evidence-backed" color="success" variant="outlined" />
              <Chip icon={<AutoAwesome />} label="AI-assisted" color="secondary" variant="outlined" />
              <Chip icon={<AccountTree />} label="Graph-aware" color="primary" variant="outlined" />
              <Button
                size="small"
                variant="outlined"
                onClick={onToggleMode}
                startIcon={mode === 'light' ? <DarkMode /> : <LightMode />}
                sx={{ alignSelf: 'center' }}
              >
                {mode === 'light' ? 'Dark mode' : 'Light mode'}
              </Button>
            </Stack>
          </Stack>
        </Container>
      </Box>

      <Container maxWidth="xl" sx={{ py: 3 }}>
        <Grid container spacing={3}>
          <Grid item xs={12} lg={8}>
            <Card>
              <CardContent>
                <Stack spacing={2}>
                  <Stack direction="row" spacing={1.5} alignItems="center">
                    <ManageSearch color="primary" />
                    <Typography variant="h2">Intelligent Search</Typography>
                  </Stack>
                  <Box component="form" onSubmit={submitSearch}>
                    <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>
                      <TextField
                        fullWidth
                        label="Concept, problem, method, author, dataset, or domain"
                        value={query}
                        onChange={(event) => setQuery(event.target.value)}
                      />
                      <Button type="submit" variant="contained" startIcon={<ManageSearch />} sx={{ minWidth: 132 }}>
                        Search
                      </Button>
                    </Stack>
                  </Box>
                  {error && <Alert severity="error">{error}</Alert>}
                  {loading && <LinearProgress />}
                  <Stack direction="row" spacing={1} useFlexGap flexWrap="wrap">
                    {(search?.sources ?? []).map((source) => (
                      <Chip
                        key={source.name}
                        label={`${source.name}: ${source.status}`}
                        size="small"
                        color={source.status === 'OK' ? 'success' : 'warning'}
                        variant="outlined"
                      />
                    ))}
                  </Stack>
                  <Stack direction="row" spacing={1} useFlexGap flexWrap="wrap">
                    {(search?.relatedConcepts ?? []).map((concept) => (
                      <Chip key={concept} label={concept} size="small" onClick={() => setQuery(concept)} />
                    ))}
                  </Stack>
                  <Grid container spacing={2}>
                    {(search?.results ?? []).map((result) => (
                      <Grid item xs={12} md={6} key={result.paper.id}>
                        <Card variant="outlined" sx={{ height: '100%', boxShadow: 'none' }}>
                          <CardContent>
                            <Stack spacing={1.2}>
                              <Stack direction="row" justifyContent="space-between" spacing={1}>
                                <Chip label={result.paper.domain} size="small" color="primary" variant="outlined" />
                                <Typography variant="body2" color="text.secondary">
                                  {Math.round(result.relevance * 100)}% match
                                </Typography>
                              </Stack>
                              <Typography variant="h3">{result.paper.title}</Typography>
                              <Typography variant="body2" color="text.secondary">
                                {result.paper.authors.join(', ') || 'Unknown authors'} | {result.paper.year || 'Unknown year'} | {result.paper.venue}
                              </Typography>
                              <Stack direction="row" spacing={1} alignItems="center" useFlexGap flexWrap="wrap">
                                <Chip label={result.paper.source} size="small" />
                                {result.paper.doi && <Chip label={`DOI: ${result.paper.doi}`} size="small" variant="outlined" />}
                              </Stack>
                              <Typography variant="body2">{result.explanation}</Typography>
                              <Divider />
                              <Typography variant="body2" color="text.secondary">
                                {result.paper.abstractText || 'No abstract was available from the connected research APIs.'}
                              </Typography>
                              <Stack direction="row" spacing={1}>
                                <Button size="small" variant="contained" startIcon={<Summarize />} onClick={() => openPaperDetails(result.paper)}>
                                  Details
                                </Button>
                                {result.paper.externalUrl && (
                                  <Button
                                    size="small"
                                    variant="outlined"
                                    startIcon={<OpenInNew />}
                                    href={result.paper.externalUrl}
                                    target="_blank"
                                    rel="noreferrer"
                                  >
                                    Source
                                  </Button>
                                )}
                              </Stack>
                            </Stack>
                          </CardContent>
                        </Card>
                      </Grid>
                    ))}
                  </Grid>
                </Stack>
              </CardContent>
            </Card>
          </Grid>

          <Grid item xs={12} lg={4}>
            <Card sx={{ height: '100%' }}>
              <CardContent>
                <Stack spacing={2}>
                  <Stack direction="row" spacing={1.5} alignItems="center">
                    <Insights color="secondary" />
                    <Typography variant="h2">Research Signals</Typography>
                  </Stack>
                  {dashboard ? (
                    <Stack spacing={2}>
                      <Typography variant="body2" color="text.secondary">
                        The dashboard now surfaces the 10 signal families that feed ResearchMind&apos;s research intelligence layer.
                      </Typography>
                      {dashboard.researchSignals.map((signal) => (
                        <Card key={signal.id} variant="outlined" sx={{ boxShadow: 'none' }}>
                          <CardContent>
                            <Stack spacing={1.15}>
                              <Stack direction="row" justifyContent="space-between" spacing={1} alignItems="flex-start">
                                <Box>
                                  <Chip label={signal.type} size="small" color="secondary" variant="outlined" sx={{ mb: 1 }} />
                                  <Typography variant="h3">{signal.title}</Typography>
                                </Box>
                                <Typography variant="body2">{Math.round(signal.confidence * 100)}%</Typography>
                              </Stack>
                              <Typography variant="body2">{signal.summary}</Typography>
                              <LinearProgress
                                variant="determinate"
                                value={signal.confidence * 100}
                                color={signal.confidence > 0.8 ? 'success' : 'warning'}
                                sx={{ height: 8, borderRadius: 8 }}
                              />
                              <Typography variant="body2" color="text.secondary">
                                {signal.explanation}
                              </Typography>
                              <Typography variant="body2" color="text.secondary">
                                Evidence: {renderPaperLinks(signal.evidencePaperIds, 'None available')}
                              </Typography>
                              {expandedSignalId === signal.id && (
                                <Box sx={{ mt: 0.5 }}>
                                  <Divider sx={{ mb: 1.25 }} />
                                  <Stack spacing={1}>
                                    <Typography variant="body2" color="text.secondary">
                                      {signalDetails(signal)}
                                    </Typography>
                                    <Typography variant="body2" color="text.secondary">
                                      Confidence is {Math.round(signal.confidence * 100)}% because this signal is supported by the papers currently retrieved for the active topic.
                                    </Typography>
                                  </Stack>
                                </Box>
                              )}
                              <Box sx={{ display: 'flex', justifyContent: 'flex-end' }}>
                                <Button
                                  size="small"
                                  variant="text"
                                  onClick={() =>
                                    setExpandedSignalId((current) =>
                                      current === signal.id ? undefined : signal.id
                                    )
                                  }
                                >
                                  {expandedSignalId === signal.id ? 'Hide details' : 'Show details'}
                                </Button>
                              </Box>
                            </Stack>
                          </CardContent>
                        </Card>
                      ))}
                      <Divider />
                      {dashboard.claimConfidence.map((claim) => (
                        <Box key={claim.claim}>
                          <Stack direction="row" justifyContent="space-between" spacing={1}>
                            <Typography variant="h3">{claim.claim}</Typography>
                            <Typography variant="body2">{Math.round(claim.score * 100)}%</Typography>
                          </Stack>
                          <LinearProgress
                            variant="determinate"
                            value={claim.score * 100}
                            color={claim.score > 0.8 ? 'success' : 'warning'}
                            sx={{ my: 1, height: 8, borderRadius: 8 }}
                          />
                          <Typography variant="body2" color="text.secondary">
                            {claim.explanation}
                          </Typography>
                        </Box>
                      ))}
                    </Stack>
                  ) : (
                    <CircularProgress size={28} />
                  )}
                </Stack>
              </CardContent>
            </Card>
          </Grid>

          <Grid item xs={12}>
            <Card>
              <CardContent>
                <Tabs value={tab} onChange={(_, value) => setTab(value)} variant="scrollable" scrollButtons="auto">
                  <Tab icon={<Insights />} iconPosition="start" label="Intelligence" />
                  <Tab icon={<AccountTree />} iconPosition="start" label="Knowledge Graph" />
                  <Tab icon={<Timeline />} iconPosition="start" label="Roadmap" />
                </Tabs>
                <Divider sx={{ mb: 3 }} />

                {tab === 0 && (
                  <Grid container spacing={2}>
                    {whyHasntThisBeenSolved && (
                      <Grid item xs={12}>
                        <Card variant="outlined" sx={{ boxShadow: 'none' }}>
                          <CardContent>
                            <Stack spacing={2}>
                              <Box>
                                <Chip label="Why-Hasn't-This-Been-Solved Engine" color="primary" variant="outlined" sx={{ mb: 1 }} />
                                <Typography variant="h3" sx={{ mb: 0.5 }}>
                                  {whyHasntThisBeenSolved.gapTitle}
                                </Typography>
                                <Typography variant="body2" color="text.secondary">
                                  ResearchMind clusters repeated blockers across the current papers and explains why the gap is still open.
                                </Typography>
                              </Box>

                              <Grid container spacing={2}>
                                <Grid item xs={12} lg={8}>
                                  <Stack spacing={1.5}>
                                    <Typography variant="h3">Top 5 causes</Typography>
                                    <Grid container spacing={1.5}>
                                      {whyHasntThisBeenSolved.causes.map((cause, index) => (
                                        <Grid item xs={12} md={6} key={cause.id}>
                                          <Card variant="outlined" sx={{ height: '100%', boxShadow: 'none' }}>
                                            <CardContent>
                                              <Stack spacing={1}>
                                                <Stack direction="row" justifyContent="space-between" spacing={1} alignItems="flex-start">
                                                  <Box>
                                                    <Chip label={`#${index + 1}`} size="small" color="secondary" variant="outlined" sx={{ mb: 1 }} />
                                                    <Typography variant="h3">{cause.title}</Typography>
                                                  </Box>
                                                  <Typography variant="body2" color="text.secondary">
                                                    {cause.impactLabel} impact
                                                  </Typography>
                                                </Stack>
                                                <Typography variant="body2">{cause.detail}</Typography>
                                                <Typography variant="body2" color="text.secondary">
                                                  Mentioned in {cause.frequency} papers
                                                </Typography>
                                                <Typography variant="body2" color="text.secondary">
                                                  Evidence: {renderPaperLinks(cause.evidencePaperIds, 'None available')}
                                                </Typography>
                                              </Stack>
                                            </CardContent>
                                          </Card>
                                        </Grid>
                                      ))}
                                    </Grid>
                                  </Stack>
                                </Grid>

                                <Grid item xs={12} lg={4}>
                                  <Card variant="outlined" sx={{ height: '100%', boxShadow: 'none' }}>
                                    <CardContent>
                                      <Stack spacing={1.5}>
                                        <Typography variant="h3">Evidence count</Typography>
                                        <Typography variant="body2" color="text.secondary">
                                          {whyHasntThisBeenSolved.evidenceCount} papers analyzed
                                        </Typography>
                                        <Divider />
                                        <Typography variant="body2">
                                          Supporting papers: {whyHasntThisBeenSolved.supportingPaperCount}
                                        </Typography>
                                        <Typography variant="body2">
                                          Contradicting papers: {whyHasntThisBeenSolved.contradictingPaperCount}
                                        </Typography>
                                        <Divider />
                                        <Typography variant="h3">Confidence score</Typography>
                                        <Typography variant="body2" color="text.secondary">
                                          {Math.round(whyHasntThisBeenSolved.confidence * 100)}% confidence based on the current evidence set.
                                        </Typography>
                                        <LinearProgress
                                          variant="determinate"
                                          value={whyHasntThisBeenSolved.confidence * 100}
                                          color={whyHasntThisBeenSolved.confidence > 0.8 ? 'success' : 'warning'}
                                          sx={{ height: 8, borderRadius: 8 }}
                                        />
                                        <Divider />
                                        <Typography variant="h3">Supporting papers</Typography>
                                        <Typography variant="body2" color="text.secondary">
                                          {renderPaperLinks(whyHasntThisBeenSolved.evidencePaperIds, 'No evidence papers available')}
                                        </Typography>
                                      </Stack>
                                    </CardContent>
                                  </Card>
                                </Grid>

                                <Grid item xs={12}>
                                  <Card variant="outlined" sx={{ boxShadow: 'none' }}>
                                    <CardContent>
                                      <Stack spacing={1.25}>
                                        <Typography variant="h3">Potential path forward</Typography>
                                        <Typography variant="body2">
                                          Future research should focus on {whyHasntThisBeenSolved.pathForward}.
                                        </Typography>
                                      </Stack>
                                    </CardContent>
                                  </Card>
                                </Grid>
                              </Grid>
                            </Stack>
                          </CardContent>
                        </Card>
                      </Grid>
                    )}
                    {[...(dashboard?.gaps ?? []), ...(dashboard?.contradictions ?? []), ...(dashboard?.trends ?? [])].map((insight) => (
                      <Grid item xs={12} md={4} key={insight.id}>
                        <Card variant="outlined" sx={{ height: '100%', boxShadow: 'none' }}>
                          <CardContent>
                            <Stack spacing={1.25}>
                              <Chip label={insight.type} size="small" color={insight.type === 'Contradiction' ? 'warning' : 'secondary'} variant="outlined" />
                              <Typography variant="h3">{insight.title}</Typography>
                              <Typography variant="body2">{insight.summary}</Typography>
                              <Typography variant="body2" color="text.secondary">
                                {insight.humanExplanation}
                              </Typography>
                              <Typography variant="body2" color="text.secondary">
                                Evidence: {renderPaperLinks(insight.evidencePaperIds, 'None available')}
                              </Typography>
                            </Stack>
                          </CardContent>
                        </Card>
                      </Grid>
                    ))}
                    <Grid item xs={12}>
                      <Card variant="outlined" sx={{ boxShadow: 'none' }}>
                        <CardContent sx={{ height: 320 }}>
                          <Typography variant="h3" sx={{ mb: 2 }}>
                            Domain maturity
                          </Typography>
                          <ResponsiveContainer width="100%" height="85%">
                            <BarChart data={maturityData}>
                              <CartesianGrid strokeDasharray="3 3" />
                              <XAxis dataKey="name" />
                              <YAxis />
                              <Tooltip />
                              <Bar dataKey="maturity" fill="#315f72" radius={[6, 6, 0, 0]} />
                            </BarChart>
                          </ResponsiveContainer>
                        </CardContent>
                      </Card>
                    </Grid>
                  </Grid>
                )}

                {tab === 1 && <KnowledgeGraph graph={graph} />}

                {tab === 2 && (
                  <Grid container spacing={2}>
                    {(dashboard?.roadmap.steps ?? []).map((step) => (
                      <Grid item xs={12} md={6} lg={4} key={step.order}>
                        <Card variant="outlined" sx={{ height: '100%', boxShadow: 'none' }}>
                          <CardContent>
                            <Stack spacing={1.2}>
                              <Chip label={`Step ${step.order}`} size="small" color="primary" sx={{ width: 'fit-content' }} />
                              <Typography variant="h3">{step.title}</Typography>
                              <Typography variant="body2">{step.objective}</Typography>
                              <Typography variant="body2" color="text.secondary">
                                Papers: {renderPaperLinks(step.recommendedPaperIds, 'None available')}
                              </Typography>
                            </Stack>
                          </CardContent>
                        </Card>
                      </Grid>
                    ))}
                  </Grid>
                )}
              </CardContent>
            </Card>
          </Grid>
        </Grid>
      </Container>
      <Dialog open={Boolean(selectedPaper)} onClose={() => setSelectedPaper(undefined)} fullWidth maxWidth="md">
        <DialogTitle>
          <Stack direction="row" spacing={1} alignItems="center" justifyContent="space-between">
            <Stack spacing={0.5}>
              <Typography variant="h2">{selectedPaper?.title}</Typography>
              <Typography variant="body2" color="text.secondary">
                Paper details and citation map
              </Typography>
            </Stack>
            <Stack direction="row" spacing={1} alignItems="center">
              <Button
                variant="text"
                size="small"
                startIcon={<OpenInNew />}
                onClick={() => setCitationMapOpen((current) => !current)}
                disabled={!selectedPaper?.references?.length}
              >
                {citationMapOpen ? 'Hide citation map' : 'Show citation map'}
              </Button>
              <IconButton onClick={() => setSelectedPaper(undefined)} aria-label="Close paper details">
                <Close />
              </IconButton>
            </Stack>
          </Stack>
        </DialogTitle>
        <DialogContent>
          {summaryLoading && <LinearProgress sx={{ mb: 2 }} />}
          {selectedPaper && (
            <Stack spacing={2}>
              <Typography color="text.secondary">
                {(selectedPaper.authors ?? []).join(', ') || 'Unknown authors'} | {selectedPaper.year || 'Unknown year'} | {selectedPaper.source}
              </Typography>
              {summary && (
                <Grid container spacing={2}>
                  {[
                    ['Problem', summary.problem],
                    ['Methodology', summary.methodology],
                    ['Results', summary.results],
                    ['Contributions', summary.contributions]
                  ].map(([title, body]) => (
                    <Grid item xs={12} md={6} key={title}>
                      <Card variant="outlined" sx={{ height: '100%', boxShadow: 'none' }}>
                        <CardContent>
                          <Typography variant="h3" sx={{ mb: 1 }}>
                            {title}
                          </Typography>
                          <Typography variant="body2">{body}</Typography>
                        </CardContent>
                      </Card>
                    </Grid>
                  ))}
                  <Grid item xs={12}>
                    <Card variant="outlined" sx={{ boxShadow: 'none' }}>
                      <CardContent>
                        <Stack spacing={1}>
                          <Typography variant="h3">Limitations</Typography>
                          {summary.limitations.map((limitation) => (
                            <Typography key={limitation} variant="body2">
                              {limitation}
                            </Typography>
                          ))}
                          <Divider />
                          <Typography variant="body2" color="text.secondary">
                            Confidence: {Math.round(summary.confidence * 100)}% | Evidence: {renderPaperLinks(summary.evidencePaperIds, 'None available')} | Generated by {summary.generatedBy}
                          </Typography>
                        </Stack>
                      </CardContent>
                    </Card>
                  </Grid>
                  {citationMapOpen && (
                    <Grid item xs={12}>
                      <Card variant="outlined" sx={{ boxShadow: 'none' }}>
                        <CardContent>
                          <Stack spacing={1.5}>
                            <Typography variant="h3">Citation map</Typography>
                            <Typography variant="body2" color="text.secondary">
                              Click a cited paper to open it in the same details format.
                            </Typography>
                            <Stack direction="row" spacing={1} useFlexGap flexWrap="wrap">
                              {(selectedPaper?.references ?? []).length ? (
                                selectedPaper!.references.map((referenceId) => (
                                  <Button
                                    key={referenceId}
                                    variant="outlined"
                                    size="small"
                                    startIcon={<OpenInNew />}
                                    onClick={() => openCitedPaper(referenceId)}
                                    disabled={citationLoadingId === referenceId}
                                  >
                                    {referenceId}
                                  </Button>
                                ))
                              ) : (
                                <Typography variant="body2" color="text.secondary">
                                  No citation references were available for this paper.
                                </Typography>
                              )}
                            </Stack>
                          </Stack>
                        </CardContent>
                      </Card>
                    </Grid>
                  )}
                </Grid>
              )}
            </Stack>
          )}
        </DialogContent>
      </Dialog>
    </Box>
  );
}
