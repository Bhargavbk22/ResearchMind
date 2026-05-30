import type { DashboardResponse, GraphResponse, Paper, PaperSummary, SearchResponse } from './types';

const API_BASE = import.meta.env.VITE_API_BASE ?? '';

let token: string | undefined;

async function ensureToken() {
  if (token) {
    return token;
  }
  const response = await fetch(`${API_BASE}/api/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email: 'researcher@researchmind.local', password: 'demo-password' })
  });
  if (!response.ok) {
    throw new Error('Unable to authenticate with ResearchMind API');
  }
  const payload = await response.json();
  token = payload.token;
  return token;
}

async function getJson<T>(path: string): Promise<T> {
  const authToken = await ensureToken();
  const response = await fetch(`${API_BASE}${path}`, {
    headers: {
      Authorization: `Bearer ${authToken}`
    }
  });
  if (!response.ok) {
    throw new Error(`Request failed: ${response.status}`);
  }
  return response.json();
}

export function searchResearch(query: string) {
  return getJson<SearchResponse>(`/api/research/search?query=${encodeURIComponent(query)}`);
}

export function loadGraph() {
  return getJson<GraphResponse>('/api/research/graph');
}

export function loadDashboard(topic: string) {
  return getJson<DashboardResponse>(`/api/research/dashboard?topic=${encodeURIComponent(topic)}`);
}

export function loadPaperSummary(paperId: string) {
  return getJson<PaperSummary>(`/api/research/papers/${encodeURIComponent(paperId)}/summary`);
}

export function loadPaper(paperId: string) {
  return getJson<Paper>(`/api/research/papers/${encodeURIComponent(paperId)}`);
}
