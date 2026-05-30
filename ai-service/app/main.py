from __future__ import annotations

import hashlib
import re
from typing import List

from fastapi import FastAPI, UploadFile
from pydantic import BaseModel


app = FastAPI(
    title="ResearchMind AI Service",
    description="Document processing and semantic intelligence service for the ResearchMind MVP.",
    version="0.1.0",
)


class SemanticRequest(BaseModel):
    text: str


class ClaimRequest(BaseModel):
    claim: str
    evidence: List[str] = []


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
    digest = hashlib.sha256(request.text.encode("utf-8")).digest()
    vector = [round((byte / 255.0) * 2 - 1, 4) for byte in digest[:32]]
    return {
        "dimensions": len(vector),
        "embedding": vector,
        "explanation": "Deterministic placeholder embedding for local development; replace with Sentence Transformers in production.",
    }


@app.post("/intelligence/claim-confidence")
def claim_confidence(request: ClaimRequest) -> dict[str, object]:
    supporting = [item for item in request.evidence if positive_signal(item)]
    contradicting = [item for item in request.evidence if negative_signal(item)]
    total = max(1, len(request.evidence))
    score = min(0.95, max(0.1, 0.5 + (len(supporting) - len(contradicting)) / (2 * total)))
    return {
        "claim": request.claim,
        "confidence": round(score, 2),
        "supporting_evidence": supporting,
        "contradicting_evidence": contradicting,
        "human_explanation": "Confidence is based on simple support/contradiction cues in this MVP. The production engine should combine citations, venues, recency, and claim graphs.",
    }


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
