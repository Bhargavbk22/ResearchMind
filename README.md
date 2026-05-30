# ResearchMind

ResearchMind is an AI-powered research intelligence and knowledge discovery platform designed to help people make sense of complex research landscapes.

It is not meant to replace researchers. It is meant to sit beside them: helping students learn unfamiliar fields, helping researchers find gaps and contradictions, helping professors monitor domains, and helping industry teams discover ideas worth exploring.

Traditional research tools are good at finding papers. ResearchMind goes further by helping users understand what those papers mean together.

## Current MVP Build

This repository now contains a runnable first version of ResearchMind:

- `frontend`: React, TypeScript, Material UI dashboard
- `backend/researchmind-api`: Spring Boot API with JWT-style authentication, search, graph, roadmap, and research intelligence endpoints
- `ai-service`: FastAPI document processing and semantic intelligence service skeleton
- `docker-compose.yml`: PostgreSQL, Neo4j, Qdrant, API, AI service, and frontend orchestration

The platform now uses live external research APIs for paper search instead of hardcoded paper records. OpenAlex is enabled by default, and Semantic Scholar is supported as a secondary source. PostgreSQL, Neo4j, Qdrant, S3, and full ML pipelines can be connected behind the same service boundaries.

Live search flow:

`User Query -> OpenAlex -> Semantic Scholar -> Merge -> Deduplicate -> Rank -> Explain`

Semantic Scholar may rate-limit anonymous requests. For better reliability, set:

```bash
SEMANTIC_SCHOLAR_API_KEY=your_key_here
```

Configurable research API settings:

```bash
RESEARCHMIND_OPENALEX_ENABLED=true
RESEARCHMIND_SEMANTIC_SCHOLAR_ENABLED=true
RESEARCHMIND_RESEARCH_PAGE_SIZE=12
RESEARCHMIND_API_TIMEOUT_SECONDS=12
RESEARCHMIND_CONTACT_EMAIL=your_email@example.com
```

## Run Locally

Backend API:

```bash
cd backend/researchmind-api
mvn spring-boot:run
```

Frontend:

```bash
cd frontend
npm install
npm run dev
```

Python AI service:

```bash
cd ai-service
python -m venv .venv
.venv\Scripts\activate
pip install -r requirements.txt
uvicorn app.main:app --reload --port 8000
```

Docker Compose:

```bash
docker compose up --build
```

Local URLs:

- Frontend: `http://localhost:5173`
- API health: `http://localhost:8090/actuator/health`
- AI service health: `http://localhost:8000/health`
- Neo4j browser: `http://localhost:7474`
- Qdrant: `http://localhost:6333`

## Why ResearchMind Exists

Researchers often face questions that simple search cannot answer:

- What should I read first?
- Which papers disagree with each other?
- What research gaps keep appearing?
- How has this idea changed over time?
- How reliable is a claim?
- Which methods from another field could help solve my problem?
- What future research directions look promising?

ResearchMind turns papers, concepts, authors, methods, datasets, claims, and citations into connected knowledge. It combines semantic search, knowledge graphs, graph analytics, NLP, vector databases, and explainable AI to make research more understandable, traceable, and useful.

## Human-Centered Vision

ResearchMind is built around one principle: AI should strengthen human judgment, not hide it.

Every insight should show its evidence. Every recommendation should explain why it appears. Every confidence score should be traceable to papers, citations, contradictions, publication quality, and recency.

The platform should feel like a thoughtful research companion:

- Patient with beginners
- Precise for experts
- Transparent about uncertainty
- Honest about conflicting evidence
- Useful across academic and industrial research
- Designed to encourage better questions, not just faster answers

## Who It Helps

### Students

Students can use ResearchMind to enter a new domain without feeling lost. The platform helps them discover foundational papers, understand relationships between concepts, and follow personalized learning roadmaps from beginner topics to open research problems.

### Researchers

Researchers can accelerate literature reviews, identify unresolved problems, compare conflicting findings, detect trends, and discover promising future directions. ResearchMind helps them move from paper collection to research understanding.

### Professors

Professors can monitor domains, supervise research directions, analyze citation networks, identify influential concepts, and guide students through complex bodies of knowledge.

### Industry Professionals

Industry teams can use ResearchMind for technology scouting, innovation discovery, competitive awareness, and cross-domain solution exploration.

## Core Experiences

### Intelligent Search Dashboard

Users can search by concepts, research problems, methods, authors, datasets, or domains. Search should understand meaning, not just keywords.

Example:

`Blockchain tax fraud`

The system should also retrieve related work on blockchain compliance, tax evasion detection, smart contract auditing, and digital financial regulation even when those exact words are not used.

### Interactive Knowledge Graph

ResearchMind visualizes how knowledge is connected:

- `Author -> WROTE -> Paper`
- `Paper -> CITES -> Paper`
- `Paper -> USES -> Dataset`
- `Paper -> BELONGS_TO -> Domain`
- `Paper -> SUPPORTS -> Claim`
- `Paper -> CONTRADICTS -> Claim`
- `Method -> APPLIED_IN -> Domain`

The graph helps users explore relationships that are difficult to see in a list of search results.

### Research Intelligence Dashboard

The dashboard presents high-level research signals:

1. Limitation Signal
2. Research Gap Signal
3. Contradiction Signal
4. Confidence Signal
5. Citation Signal
6. Trend Signal
7. Evolution Signal
8. Cross-Domain Signal
9. Author Influence Signal
10. Institution Signal

These signals summarize what the papers collectively say, not just which papers were retrieved. Each signal includes evidence trails and a confidence score so users can inspect the reasoning behind the insight.

The goal is not to give final answers, but to help users decide where to look deeper.

### Concept Evolution Timeline

ResearchMind shows how ideas develop over time.

Example:

`Machine Learning -> Deep Learning -> Transformers -> Large Language Models`

This helps users understand how concepts build on, improve, or challenge earlier work.

## Intelligence Engines

### Research Gap Discovery

The platform analyzes limitations, future work sections, unresolved problems, and repeated challenges across papers.

Example insight:

> Scalable smart-contract-based tax compliance systems remain underexplored, even though scalability appears as a recurring limitation across many related papers.

### Contradiction Detection

ResearchMind identifies opposing conclusions, conflicting experimental results, and disputed methodologies.

It should not simply say that papers disagree. It should help explain possible reasons, such as dataset differences, evaluation metrics, assumptions, time period, sample size, or experimental setup.

### Confidence Scoring

The platform estimates confidence in research claims using factors such as:

- Number of supporting papers
- Number of contradicting papers
- Citation quality
- Publication venue quality
- Recency
- Methodological strength

Example:

`Claim: Smart contracts reduce tax fraud`

ResearchMind could show:

- Supporting papers: 42
- Contradicting papers: 5
- Confidence score: 84%

### Research Signal Layer

ResearchMind turns paper-level metadata into a structured intelligence layer:

- Limitation signals cluster recurring constraints such as scalability or privacy.
- Research gap signals point to unresolved problems and future work.
- Contradiction signals highlight conflicting findings across papers.
- Confidence signals summarize how much support a claim has.
- Citation signals surface the most influential papers.
- Trend signals show whether a topic is growing, flattening, or declining.
- Evolution signals track how methods change over time.
- Cross-domain signals identify transfer opportunities between fields.
- Author influence signals highlight prolific or high-impact researchers.
- Institution signals highlight the organizations most active in the topic.

- Confidence score: `86%`
- Supporting papers: `42`
- Contradicting papers: `5`
- Key evidence: linked papers, claims, and explanations

### Knowledge Evolution

ResearchMind tracks how ideas are improved, extended, adapted, or replaced.

This helps users see research as a living conversation rather than a static archive.

### Cross-Domain Innovation

The platform identifies methods from one field that may help solve problems in another.

Example:

- Source domain: Healthcare anomaly detection
- Target domain: Blockchain fraud detection
- Possible connection: Similar pattern-recognition problem under different data constraints

### Research Roadmap Generation

ResearchMind creates personalized learning paths.

Example for `Smart Contract Security`:

1. Foundational papers
2. Core concepts
3. Important datasets and tools
4. Advanced methods
5. Current challenges
6. Open research problems
7. Suggested next papers

### Research Trend Forecasting

The platform analyzes publication growth, citation activity, emerging concepts, and declining areas to help users understand where a field may be heading.

## Explainable AI Principles

ResearchMind should answer these questions for every recommendation:

- Why was this recommended?
- Which papers support it?
- Which papers contradict it?
- What evidence was used?
- How confident is the system?
- What uncertainty remains?

No black-box insight should be treated as final. The user should always be able to inspect the reasoning trail.

## Platform Architecture

ResearchMind is designed as a cloud-native, production-grade system.

### Frontend

- React
- TypeScript
- Material UI

The interface should be clear, calm, and research-focused. It should support exploration without overwhelming users.

### API Gateway

- Spring Cloud Gateway

Responsibilities:

- Request routing
- Authentication
- Rate limiting
- API security
- Monitoring

### Backend Services

- Spring Boot
- Spring Security
- JWT authentication

Services:

- User Service
- Paper Service
- Knowledge Graph Service
- Recommendation Service
- Research Intelligence Service

### Document Processing

- Python
- PyMuPDF
- pdfplumber

Extracted paper structure:

- Title
- Authors
- Abstract
- Keywords
- References
- Methodology
- Results
- Limitations
- Future work

### NLP And Semantic Understanding

- Python
- Sentence Transformers
- BERT-based models

Responsibilities:

- Embedding generation
- Topic clustering
- Semantic relationship detection
- Semantic search

### Knowledge Graph

- Neo4j

Stores:

- Citation networks
- Concept relationships
- Author-paper relationships
- Claim support and contradiction links
- Domain-method relationships

### Vector Intelligence

- Qdrant

Stores semantic vectors for:

- Papers
- Concepts
- Claims
- Authors
- Topics

Enables:

- Similar paper discovery
- Concept similarity
- Research recommendation
- Semantic retrieval

### Data Storage

- PostgreSQL for users, metadata, preferences, and activity logs
- Neo4j for graph relationships
- Qdrant for embeddings
- AWS S3 for PDFs, reports, and datasets

### Cloud And Infrastructure

- AWS EC2
- AWS S3
- AWS CloudWatch
- Docker
- Docker Compose

All services should be containerized and deployable through Docker Compose.

## Security

ResearchMind should include:

- JWT authentication
- Role-based access control
- Secure API gateway
- Encrypted storage
- Secure file upload validation
- Audit-friendly activity logging

## Non-Functional Goals

### Scalability

The platform should support millions of papers, claims, embeddings, and graph relationships.

### Reliability

The system should include backup, recovery, and monitoring mechanisms suitable for production deployment.

### Performance

Semantic search should return results in under two seconds for common queries.

### Explainability

Every AI-generated insight should be evidence-backed, inspectable, and presented with uncertainty.

### Human Trust

ResearchMind should make users more confident in their own reasoning. It should help them ask sharper questions, compare evidence, and make informed research decisions.

## Expected Outcome

ResearchMind should become more than a paper search engine. It should become a research intelligence platform that helps people:

- Understand knowledge
- Connect ideas
- Discover research gaps
- Detect contradictions
- Measure confidence in claims
- Predict trends
- Explore cross-domain innovation
- Build personalized research roadmaps
- Accelerate discovery through explainable AI

The final platform should demonstrate strong practical knowledge of:

- Spring Boot
- AWS
- Docker
- Neo4j
- PostgreSQL
- Qdrant
- NLP
- Semantic search
- Knowledge graphs
- Explainable AI
- Distributed system design
- Research intelligence systems
