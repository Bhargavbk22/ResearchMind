from __future__ import annotations

import json
import os
import re
from typing import List, Optional

from anthropic import Anthropic
from fastapi import FastAPI, HTTPException, UploadFile
from pydantic import BaseModel, ConfigDict, Field
from qdrant_client import QdrantClient, models
from sentence_transformers import SentenceTransformer


app = FastAPI(
    title="ResearchMind AI Service",
    description="Document processing and semantic intelligence service for the ResearchMind MVP.",
    version="0.1.0",
)

EMBEDDING_MODEL_NAME = os.getenv("SENTENCE_TRANSFORMER_MODEL", "all-MiniLM-L6-v2")
QDRANT_URL = os.getenv("QDRANT_URL", "http://qdrant:6333")
QDRANT_COLLECTION = "papers"
EMBEDDING_DIMENSION = 384

embedding_model = SentenceTransformer(EMBEDDING_MODEL_NAME)
qdrant_client = QdrantClient(url=QDRANT_URL)
anthropic_api_key = os.getenv("ANTHROPIC_API_KEY", "").strip()
anthropic_client = Anthropic(api_key=anthropic_api_key) if anthropic_api_key else None


class SemanticRequest(BaseModel):
    text: str
    paper_id: Optional[str] = Field(default=None, alias="paperId")
    title: Optional[str] = None

    model_config = ConfigDict(populate_by_name=True)


class SimilarRequest(BaseModel):
    text: str
    top_k: int = 10


class PaperInput(BaseModel):
    id: str
    title: str
    abstract: str = ""


class AnalyzePapersRequest(BaseModel):
    topic: str
    papers: List[PaperInput]


class ClaimRequest(BaseModel):
    claim: str
    evidence: List[str] = []


class AnalyzePaperResponse(BaseModel):
    gaps: List[str]
    contradictions: List[List[str]]
    limitations: List[str]
    confidence_score: float
    evolution: List[str] = []


@app.on_event("startup")
def startup() -> None:
    ensure_qdrant_collection()


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "healthy"}


@app.post("/documents/extract")
async def extract_document(file: UploadFile) -> dict[str, object]:
    content = await file.read()
    sample = content[:4000].decode("utf-8", errors="ignore")
    title = first_non_empty_line(sample) or file.filename or "Untitled research paper"
    return {
        "title": title[:180],
        "authors": [],
        "abstract": find_section(sample, "abstract"),
        "keywords": extract_keywords(sample),
        "limitations": find_section(sample, "limitations"),
        "future_work": find_section(sample, "future work"),
        "references": [],
        "note": "This MVP endpoint extracts plain text heuristically. PDF parsing libraries are included for the production pipeline.",
    }


@app.post("/semantic/embed")
def embed(request: SemanticRequest) -> dict[str, object]:
    vector = embed_text(request.text)
    stored = False
    if request.paper_id:
        ensure_qdrant_collection()
        qdrant_client.upsert(
            collection_name=QDRANT_COLLECTION,
            points=[
                models.PointStruct(
                    id=request.paper_id,
                    vector=vector,
                    payload={
                        "paper_id": request.paper_id,
                        "title": request.title or request.paper_id,
                        "text": request.text,
                    },
                )
            ],
        )
        stored = True
    return {
        "dimensions": len(vector),
        "embedding": vector,
        "stored": stored,
        "explanation": "Sentence-transformers embedding using all-MiniLM-L6-v2.",
    }


@app.post("/semantic/similar")
def similar(request: SimilarRequest) -> dict[str, object]:
    ensure_qdrant_collection()
    vector = embed_text(request.text)
    hits = qdrant_client.search(
        collection_name=QDRANT_COLLECTION,
        query_vector=vector,
        limit=max(1, min(10, request.top_k)),
        with_payload=True,
    )
    return {
        "results": [
            {
                "paper_id": str(hit.payload.get("paper_id", hit.id)),
                "score": round(float(hit.score), 4),
                "title": hit.payload.get("title", ""),
            }
            for hit in hits
        ]
    }


@app.post("/intelligence/claim-confidence")
def claim_confidence(request: ClaimRequest) -> dict[str, object]:
    claim_vector = embed_text(request.claim)
    similarities = [cosine_similarity(claim_vector, embed_text(item)) for item in request.evidence]
    supporting = [item for item, similarity in zip(request.evidence, similarities) if similarity >= 0.25]
    contradicting = [item for item, similarity in zip(request.evidence, similarities) if similarity <= 0.05]
    if similarities:
        mean_similarity = sum(similarities) / len(similarities)
        score = min(0.95, max(0.1, (mean_similarity + 1.0) / 2.0))
    else:
        score = 0.5
    return {
        "claim": request.claim,
        "confidence": round(score, 2),
        "supporting_evidence": supporting,
        "contradicting_evidence": contradicting,
        "human_explanation": "Confidence is based on cosine similarity between the claim and each evidence item.",
    }


@app.post("/intelligence/analyze-papers")
def analyze_papers(request: AnalyzePapersRequest) -> dict[str, object]:
    if anthropic_client is None:
        raise HTTPException(status_code=503, detail="ANTHROPIC_API_KEY is required for paper analysis")

    papers_payload = [
        {
            "id": paper.id,
            "title": paper.title,
            "abstract": paper.abstract,
        }
        for paper in request.papers
    ]
    prompt = build_analysis_prompt(request.topic, papers_payload)
    response = anthropic_client.messages.create(
        model="claude-sonnet-4-20250514",
        max_tokens=1600,
        temperature=0,
        messages=[{"role": "user", "content": prompt}],
    )
    text = "".join(block.text for block in response.content if getattr(block, "type", "") == "text")
    data = extract_json_object(text)
    parsed = AnalyzePaperResponse.model_validate(data)
    return parsed.model_dump()


def first_non_empty_line(text: str) -> str:
    for line in text.splitlines():
        cleaned = line.strip()
        if cleaned:
            return cleaned
    return ""


def find_section(text: str, section: str) -> str:
    pattern = re.compile(rf"{section}\s*[:\n]\s*(.+?)(?:\n[A-Z][A-Za-z ]{{2,}}[:\n]|\Z)", re.IGNORECASE | re.DOTALL)
    match = pattern.search(text)
    if not match:
        return ""
    return " ".join(match.group(1).split())[:1000]


def extract_keywords(text: str) -> list[str]:
    words = re.findall(r"[A-Za-z][A-Za-z\-]{4,}", text.lower())
    stop = {"research", "paper", "using", "based", "study", "results", "method", "methods"}
    ranked = sorted({word for word in words if word not in stop}, key=lambda word: (-words.count(word), word))
    return ranked[:10]


def positive_signal(text: str) -> bool:
    return any(term in text.lower() for term in ["improve", "support", "increase", "effective", "reduce"])


def negative_signal(text: str) -> bool:
    return any(term in text.lower() for term in ["limit", "contradict", "decrease", "fail", "risk"])


def ensure_qdrant_collection() -> None:
    if not qdrant_client.collection_exists(QDRANT_COLLECTION):
        qdrant_client.create_collection(
            collection_name=QDRANT_COLLECTION,
            vectors_config=models.VectorParams(size=EMBEDDING_DIMENSION, distance=models.Distance.COSINE),
        )


def embed_text(text: str) -> list[float]:
    vector = embedding_model.encode(text or "", normalize_embeddings=True)
    return [float(value) for value in vector.tolist()]


def cosine_similarity(left: list[float], right: list[float]) -> float:
    return sum(l * r for l, r in zip(left, right))


def build_analysis_prompt(topic: str, papers: list[dict[str, str]]) -> str:
    paper_lines = []
    for index, paper in enumerate(papers, start=1):
        paper_lines.append(
            f"Paper {index}\nID: {paper['id']}\nTitle: {paper['title']}\nAbstract: {paper['abstract']}"
        )

    return (
        "You are an expert research analyst.\n"
        f"Topic: {topic}\n\n"
        "You are given paper titles and abstracts. Use only the provided evidence. Do not invent reasons.\n"
        "Group similar causes together and rank them by importance.\n"
        "Return JSON only with this shape:\n"
        "{\n"
        '  "gaps": ["..."],\n'
        '  "contradictions": [["Paper A reason", "Paper B reason"]],\n'
        '  "limitations": ["..."],\n'
        '  "confidence_score": 0.0,\n'
        '  "evolution": ["..."]\n'
        "}\n\n"
        "Papers:\n"
        + "\n\n".join(paper_lines)
    )


def extract_json_object(text: str) -> dict[str, object]:
    stripped = text.strip()
    if stripped.startswith("```"):
      stripped = re.sub(r"^```(?:json)?", "", stripped).strip()
      stripped = re.sub(r"```$", "", stripped).strip()

    start = stripped.find("{")
    end = stripped.rfind("}")
    if start == -1 or end == -1 or end < start:
        raise ValueError("Claude response did not contain JSON")
    return json.loads(stripped[start : end + 1])
