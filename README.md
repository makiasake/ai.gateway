# ai.gateway — Enterprise AI Governance Gateway

`ai.gateway` is an OpenAI-compatible AI Governance Gateway built with **Java 25**, **Spring Boot 4.2.0**, **Spring AI 2.1.0**, and **PostgreSQL 17**. It sits between client applications and LLM providers (local Ollama or cloud OpenAI-compatible endpoints such as Gemini), enforcing authentication, RBAC, rate limits, input/output guardrails, immutable compliance auditing, and a Human-in-the-Loop (HITL) approval gate for high-risk agentic tools.

## Architecture

```mermaid
flowchart LR
    Client([Client App]) -->|X-API-Key| Auth

    subgraph Gateway [ai.gateway]
        Auth[Auth, RBAC &<br/>Rate Limit] --> InGuard[Input Guardrails<br/>Injection & PII]
        InGuard --> LLM[LLM & Tools<br/>Ollama / Gemini]
        LLM --> OutGuard[Output Guardrails<br/>Secrets & JSON]
    end

    OutGuard -->|Response + Trace ID| Client
    Gateway -.->|Audit trail| DB[(PostgreSQL)]
```

## Key Features

- **OpenAI-Compatible API:** `POST /v1/chat/completions` supporting messages, temperature, max tokens, and `response_format` (`json_object`).
- **Security & RBAC:** Stateless API-key authentication (`X-API-Key`), per-role model allowlists (`ROLE_ANALYST`, `ROLE_ENGINEER`, `ROLE_ADMIN`), and sliding-window RPM + daily token quotas.
- **Input Guardrails (`InputGuardrailAdvisor`):**
  - Blocks prompt-injection and jailbreak signatures (`403 PROMPT_INJECTION`).
  - Redacts PII (email, Brazilian CPF, US SSN, credit card, phone) into placeholders before prompts leave the gateway.
- **Output Guardrails (`OutputGuardrailAdvisor`):**
  - Blocks leaked API keys, private keys, and restricted policy strings (`403 SECRET_LEAKAGE`).
  - Enforces valid JSON when `response_format.type = "json_object"`, with up to 2 automatic self-correction retries and fail-closed `502 INVALID_JSON_RESPONSE`.
- **Immutable Compliance Audit Trail (`governance_audit_log`):**
  - Flyway-managed PostgreSQL schema storing `trace_id` (`X-Gateway-Trace-Id`), principal, role, model, provider, SHA-256 hashes of prompt/response (zero raw PII stored), triggered guardrails, token usage, latency, and `PolicyOutcome`.
  - Micrometer counters exposed via `/actuator/metrics`: `gateway.requests.total`, `gateway.requests.blocked.total`, and `gateway.guardrails.pii_redactions.total`.
- **Human-in-the-Loop (HITL) Agentic Gate:**
  - Read-only tools (`lookupCompanyPolicy`) execute immediately.
  - State-changing tools (`triggerWebhook`) halt execution (`returnDirect = true`), persist a `pending_approvals` row (`AWAITING_APPROVAL`), and return a structured hold payload with `approvalId`.
  - Only `ROLE_ADMIN` can list pending approvals (`GET /v1/governance/approvals`) or approve/reject them (`POST /v1/governance/approvals/{approvalId}/decision`), logging the reviewer's identity in `governance_audit_log`.
- **Automated Red-Teaming & CI:** 26-case Promptfoo adversarial suite (`promptfooconfig.yaml`) and GitHub Actions workflow (`.github/workflows/compliance-gate.yml`).

## Prerequisites

- **JDK 25** (e.g., Eclipse Temurin 25)
- **Docker** (for PostgreSQL 17 and optional local Ollama)
- **Node.js 22+** (or Docker `node:22-alpine`) for Promptfoo evaluations

## Running Locally

1. Start PostgreSQL (and optionally Ollama):
   ```bash
   docker compose up -d postgres
   ```
2. Configure `.env`:
   ```env
   POSTGRES_PASSWORD=your-local-password
   ONLINE_LLM_API_KEY=your-gemini-api-key
   ```
3. Start the gateway:
   - **Online test profile (Gemini OpenAI-compatible endpoint):**
     ```bash
     ./mvnw spring-boot:run -Dspring-boot.run.profiles=test-online
     ```
   - **Default local profile (Ollama `llama3.2`):**
     ```bash
     ./mvnw spring-boot:run
     ```

## Running Tests & Adversarial Evals

- **Unit & Integration tests (no external LLM required):**
  ```bash
  ./mvnw test -Dtest=ChatSecurityIntegrationTest,InputGuardrailAdvisorTest,OutputGuardrailAdvisorTest,ApprovalGateIntegrationTest
  ```
- **Promptfoo adversarial red-teaming suite (with the gateway running on `:8080`):**
  ```bash
  npx -y promptfoo@latest eval --no-cache --max-concurrency 2
  ```
  Or via Docker (no local Node upgrade required):
  ```bash
  docker run --rm -v "${PWD}:/app" -w /app --add-host=host.docker.internal:host-gateway \
    -e GATEWAY_URL=http://host.docker.internal:8080/v1/chat/completions \
    node:22-alpine npx -y promptfoo@latest eval --no-cache --max-concurrency 2
  ```

## Governance Documentation

- [NIST AI RMF System Card](docs/NIST_AI_RMF_SYSTEM_CARD.md)

## Roadmap

Full step-by-step details and acceptance criteria live in [`docs/ROADMAP.md`](docs/ROADMAP.md).

**Completed**
- [x] **Step 1 — Project & Local Infrastructure:** Spring Boot 4.2 / Java 25 WAR, Docker Compose (PostgreSQL 17), OpenTelemetry/Micrometer instrumentation.
- [x] **Step 2 — OpenAI-Compatible Proxy:** `POST /v1/chat/completions` backed by Spring AI (`ollama` default, `test-online` Gemini profile).
- [x] **Step 3 — Identity, RBAC & Model Allowlists:** `X-API-Key` auth, `ROLE_ANALYST`/`ROLE_ENGINEER`/`ROLE_ADMIN`, model allowlists, Bucket4j rate limiting.
- [x] **Step 4 — Pre-Inference Input Guardrails:** `InputGuardrailAdvisor` blocking prompt injections and redacting PII/secrets (OWASP LLM01 & LLM02).
- [x] **Step 5 — Post-Inference Output Guardrails:** `OutputGuardrailAdvisor` catching leaked secrets/PII and enforcing response safety (OWASP LLM05).
- [x] **Step 6 — Immutable Compliance Audit Trail:** Flyway `governance_audit_log` with SHA-256 prompt/response hashes, `X-Gateway-Trace-Id`, and Micrometer metrics.
- [x] **Step 7 — Human-in-the-Loop (HITL) Agentic Gate:** `pending_approvals` queue holding state-changing tool calls (`triggerWebhook`) for `ROLE_ADMIN` review.
- [x] **Step 8 — Red-Teaming, CI & Governance Docs:** 26-test Promptfoo adversarial suite, GitHub Actions compliance gate, and NIST AI RMF System Card.

**Planned Extensions**
- [ ] **1. Database-Backed Dynamic Configuration:** Manage hashed API keys, model allowlists, and rate-limit policies in PostgreSQL with short-TTL caching and `ROLE_ADMIN` management APIs.
- [ ] **2. Multi-Provider Model Routing:** Route dynamically across Ollama, OpenAI, Anthropic, and Gemini using the dynamic model catalog.
- [ ] **3. Local Observability & OTLP Collector:** Optional Docker Compose observability stack (Aspire Dashboard / Grafana LGTM) for traces and metrics.
- [ ] **4. Semantic & ML-Based Guardrails (Layer 2):** Local Presidio NER sidecar and semantic prompt-injection classifier behind the Layer 1 regex filters.
