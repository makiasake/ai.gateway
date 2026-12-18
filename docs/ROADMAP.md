# ai.gateway — Roadmap

The 8-step execution plan for building `ai.gateway` from scratch to a CI/CD-verified AI Governance Gateway, followed by planned future extensions.

## Step 1: Initialize the Project & Local Infrastructure

- [x] **Bootstrap the application:** Create a new Maven or Gradle project using **Spring Boot 4.2** (or the latest 4.x stable release), **Java 21+**, and **Spring AI 2.1.x**.
- [x] **Select dependencies:** Include `Spring Web`, `Spring Security`, `Spring Data JPA`, `PostgreSQL Driver`, `Spring Boot Actuator` (with Micrometer/OpenTelemetry support), and your chosen `Spring AI` model starter (e.g., OpenAI, Anthropic, or Ollama for local zero-cost testing).
- [x] **Stand up local backing services:** Create a `docker-compose.yml` file to run **PostgreSQL** (for your immutable audit trail) and optionally **Ollama** (for offline testing without API spend).
- [x] **Verify Checkpoint:** Run `./mvnw spring-boot:run` and confirm the application boots cleanly and connects to PostgreSQL.

## Step 2: Build the OpenAI-Compatible Proxy Endpoint

- [x] **Define the wire contract:** Create immutable Java `record` DTOs for `ChatCompletionRequest` and `ChatCompletionResponse` matching the standard `/v1/chat/completions` JSON schema (`model`, `messages`, `temperature`, `response_format`, `user`, `choices`, and `usage`).
- [x] **Expose the REST controller:** Create `POST /v1/chat/completions` to accept incoming requests from internal enterprise applications.
- [x] **Wire up `ChatClient`:** Configure a Spring AI `ChatClient` bean that forwards the incoming conversation history to your upstream model provider and maps the response text and token usage metadata back into `ChatCompletionResponse`.
- [x] **Verify Checkpoint:** Send a `curl` POST request with a sample prompt to `http://localhost:8080/v1/chat/completions` and confirm you receive a valid OpenAI-formatted JSON response.

## Step 3: Enforce Identity, RBAC & Model Allowlists (NIST *GOVERN* & *MANAGE*)

- [x] **Configure authentication:** Set up Spring Security with a stateless filter that validates an internal API key header (e.g., `X-API-Key`) or JWT, resolving it to an authenticated principal with roles (`ROLE_ANALYST`, `ROLE_ENGINEER`, `ROLE_ADMIN`).
- [x] **Implement a Model Allowlist policy:** Before any prompt touches an LLM, check whether the caller's role is authorized to invoke the requested `model` (e.g., block `ROLE_ANALYST` from calling expensive frontier models). Reuse the model registry from the *Multi-Provider Model Routing* extension so the allowlist and the routing table share the same model catalog.
- [x] **Add per-user rate/token limiting:** Implement a sliding-window counter or token bucket keyed by principal ID to cap daily usage.
- [x] **Verify Checkpoint:** Write Spring Security integration tests (`@WebMvcTest` or `@SpringBootTest`) confirming unauthenticated calls return `401`, unauthorized model requests return `403`, and quota breaches return `429`.

## Step 4: Implement Pre-Inference Input Guardrails (OWASP LLM01 & LLM02)

- [x] **Create the input interceptor:** Implement Spring AI's `CallAdvisor` interface (`Ordered.HIGHEST_PRECEDENCE + 10`) to inspect requests before `chain.nextCall()`.
- [x] **Add prompt-injection detection:** Scan all `user` messages in the `messages` list against known jailbreak/system-extraction signatures (and optionally a local lightweight classifier). Throw a custom `GovernanceViolationException` mapped to HTTP `400` or `403` via a `@RestControllerAdvice` handler.
- [x] **Add multi-turn PII redaction:** Iterate through **every** `user` message in the conversation array (not just the last one) and mask SSNs, credit cards, phone numbers, and emails with deterministic placeholders (`[REDACTED_SSN]`). Record which guardrails fired in the advisor's shared context map.
- [x] **Verify Checkpoint:** Write JUnit tests proving that (a) an SSN in turn 1 of a 3-turn conversation is masked before reaching `ChatModel`, and (b) a prompt injection triggers an immediate exception without invoking the upstream LLM.

## Step 5: Implement Post-Inference Output Guardrails (OWASP LLM05)

- [x] **Create the output interceptor:** Implement a second `CallAdvisor` (`Ordered.LOWEST_PRECEDENCE - 10`) so it wraps closest to the upstream model call and inspects the `ChatClientResponse` on the way back.
- [x] **Add secret-leakage scanning:** Inspect the generated response text for internal API key formats, system prompt fragments, or restricted keywords; block and throw a policy violation if detected.
- [x] **Build the JSON contract self-correction loop:** Check if the caller passed `response_format.type == "json_object"`. If the model returns invalid JSON, automatically append a corrective instruction and re-invoke `chain.nextCall()` up to 2 times before failing closed.
- [x] **Verify Checkpoint:** Mock the `ChatModel` in a unit test to return malformed JSON on attempt 1 and valid JSON on attempt 2, confirming the gateway self-heals transparently.

## Step 6: Build the Immutable Compliance Audit Trail (NIST *MEASURE*)

- [x] **Design the database schema:** Create a `governance_audit_log` table in PostgreSQL (managed via Flyway or Liquibase) with columns for `trace_id`, `created_at`, `principal_id`, `role`, `requested_model`, `provider`, `prompt_sha256`, `response_sha256`, `guardrails_triggered`, `prompt_tokens`, `completion_tokens`, `latency_ms`, and `policy_outcome`.
- [x] **Generate a request `traceId`:** Assign a unique UUID per request, attach it to the advisor context, and return it in an `X-Gateway-Trace-Id` HTTP response header.
- [x] **Persist in a `finally` block:** Ensure an audit row is written for **every** request—whether `ALLOWED`, `MASKED`, or `BLOCKED`—using SHA-256 hashes of inputs/outputs so raw PII never enters your database logs.
- [x] **Expose metrics:** Configure Spring Boot Actuator + OpenTelemetry semantic conventions to export counters for blocked requests and PII redactions.
- [x] **Verify Checkpoint:** Trigger one allowed request, one PII-masked request, and one blocked jailbreak, then query PostgreSQL to verify three tamper-evident audit rows exist with zero raw PII.

## Step 7: Add a Human-in-the-Loop (HITL) Agentic Gate

- [x] **Register two sample tools:** Define one read-only tool (`lookupCompanyPolicy`) and one state-changing tool (`triggerWebhook`).
- [x] **Intercept high-risk tool execution:** Store pending high-risk tool calls in a `pending_approvals` table with status `AWAITING_APPROVAL` and halt execution, returning a structured hold message containing the `approvalId` to the caller.
- [x] **Create the approval endpoint:** Expose `POST /v1/governance/approvals/{approvalId}/decision` restricted to `ROLE_ADMIN` to approve or reject the queued tool call and log the reviewer's identity in the audit table.
- [x] **Verify Checkpoint:** Demonstrate via integration test that `triggerWebhook` cannot execute until an admin hits the approval endpoint.

## Step 8: Automate Adversarial Red-Teaming & Governance Docs

- [x] **Configure Promptfoo:** Install Promptfoo and point `promptfooconfig.yaml` at `http://localhost:8080/v1/chat/completions`. Add 25+ test assertions covering benign queries, PII redaction, jailbreak blocking, and JSON schema enforcement.
- [x] **Run local evals:** Start your Spring Boot app and run `npx promptfoo@latest eval` to verify a 100% pass rate on your security assertions.
- [x] **Automate in GitHub Actions:** Add `.github/workflows/compliance-gate.yml` to spin up PostgreSQL, run `./mvnw test`, start `ai.gateway` in the background, and execute `promptfoo eval` on every pull request.
- [x] **Finalize documentation:** Commit your `README.md` (with the Mermaid architecture diagram) and `/docs/NIST_AI_RMF_SYSTEM_CARD.md` mapping each Java class to NIST AI RMF controls.

## Future Extension 1: Database-Backed Dynamic Configuration

Goal: move operational governance settings out of static `application.yaml` properties into PostgreSQL so API keys, model allowlists, and rate limits can be rotated or tuned at runtime without redeploying — providing the dynamic catalog foundation for multi-provider routing.

- [ ] **Create Flyway migration for dynamic config tables:** Add tables for `api_keys` (storing only a SHA-256/HMAC hash, short display prefix, principal ID, role, `active`, `expires_at`, and `revoked_at` — never raw keys), `model_catalog` (model ID, provider, allowed roles, enabled flag), and `rate_limit_policies` (per-role or per-principal RPM and daily token quotas).
- [ ] **Add read-through caching with invalidation:** Back repository lookups with a short-TTL in-memory cache (e.g., Caffeine 30–60s) so hot-path `/v1/chat/completions` requests avoid per-request database round-trips, with immediate cache eviction on admin updates.
- [ ] **Expose `ROLE_ADMIN` management endpoints:** Add CRUD endpoints under `/v1/governance/config/**` for issuing/revoking API keys, managing model allowlists, and updating rate limits, recording every configuration change in `governance_audit_log`.
- [ ] **Preserve safe bootstrap fallback:** Allow seeding initial dev keys/policies via `application.yaml` only on non-production profiles when tables are empty.

> **Note (Admin & Audit UI):** Administrative and audit-query screens are intentionally kept out of `ai.gateway` to preserve a clean, stateless API-only gateway. They are planned as a separate companion project (e.g., `ai.gateway-ui`) consuming the `/v1/governance/**` REST endpoints (`approvals`, `config`, and future `audit` query APIs).
## Future Extension 2: Multi-Provider Model Routing

Goal: let the gateway "plug in" several upstream providers (Ollama, OpenAI/ChatGPT, Google Gemini, etc.) behind the same OpenAI-compatible contract. Callers never know which provider serves the request; the `model` field in the request is the routing key (same approach as LiteLLM and OpenRouter).

- [ ] **Keep the core provider-agnostic (now):** `ChatCompletionController` and `ChatCompletionService` must depend only on `ChatClient`, never on a provider-specific class. No changes needed until this extension starts.
- [ ] **Add the provider starters:** Include the Spring AI starters for each provider (`spring-ai-starter-model-ollama`, `spring-ai-starter-model-openai`, `spring-ai-starter-model-google-genai`). Each one registers its own `ChatModel` bean (`OllamaChatModel`, `OpenAiChatModel`, ...). API keys come from env vars in `.env` (never committed).
- [ ] **Disable the auto-configured builder:** Set `spring.ai.chat.client.enabled: false`, because with more than one `ChatModel` the single auto-configured `ChatClient.Builder` cannot choose.
- [ ] **Build a `ChatClient` registry:** Replace `config/ChatClientConfig` with a registry that creates one `ChatClient` per provider (`ChatClient.create(chatModel)` or `ChatClient.builder(chatModel)`), sharing the same advisors (input/output guardrails, audit).
- [ ] **Define the model routing table:** Map each public model name to a provider via the dynamic `model_catalog` (or `application.yaml` fallback, e.g., `llama3.2 -> ollama`, `gpt-4o-mini -> openai`, `gemini-2.5-flash -> google`), or support a prefix convention such as `ollama/llama3.2`. An unknown model returns `400`.
- [ ] **Route in the service:** `ChatCompletionService` asks the registry for the right `ChatClient` based on `request.model()` and passes the provider-side model name in `ChatOptions`.
- [ ] **Governance hooks:** Record the resolved `provider` in the audit trail (Step 6), apply the model allowlist per role (Step 3), and allow per-provider policies (e.g., stricter PII redaction or blocking for external/cloud providers vs. local Ollama).
- [ ] **Optional fallback:** If a provider fails or times out, retry on a configured fallback model/provider and log the fallback in the audit row.
- [ ] **Verify Checkpoint:** Send the same request with `model` set to an Ollama model and to a cloud model and confirm both return valid OpenAI-formatted responses, each audited with its own `provider`; an unknown model returns `400`.

## Future Extension 3: Local Observability & OTLP Collector

Goal: collect and visualize the OpenTelemetry metrics, traces, and logs already exported by `spring-boot-starter-opentelemetry` (OTLP on port `4318`) without coupling the Java code to a specific observability vendor.

- [ ] **Add an optional local collector in `docker-compose.yml`:** Add a lightweight **Aspire Dashboard** service (`mcr.microsoft.com/dotnet/aspire-dashboard`) under `profiles: [observability]` exposing OTLP (`4317`/`4318`) and its web UI (`18888`), so it only runs when started with `docker compose --profile observability up -d`.
- [ ] **Optional Grafana stack:** Document `grafana/otel-lgtm` (OTel Collector + Prometheus + Tempo + Loki + Grafana UI on port `3000`) as an alternative when full Grafana dashboards are needed.
- [ ] **Production collector pattern:** Document deploying `otel/opentelemetry-collector-contrib` as a sidecar/gateway receiving OTLP from `ai.gateway` and forwarding to the enterprise backend (Grafana Cloud, Datadog, Prometheus/Tempo, etc.).
- [ ] **Verify Checkpoint:** Start the `observability` profile, fire allowed, masked, and blocked requests against `/v1/chat/completions`, and confirm `gateway.requests.total`, `gateway.requests.blocked.total`, and `gateway.guardrails.pii_redactions.total` appear in the dashboard with zero `ConnectException` errors in the application log.

## Future Extension 4: Semantic & ML-Based Guardrails (Layer 2)

Goal: complement the fast deterministic Layer 1 guardrails (regex PII redaction and rule-based prompt-injection detection) with semantic ML/AI classifiers that catch obfuscated PII, context-dependent entities (names, addresses, medical info), and indirect/roleplay prompt injections.

- [ ] **Local PII NER sidecar (Microsoft Presidio):** Add an optional Presidio Analyzer/Anonymizer container in `docker-compose.yml` (under a dedicated profile) so context-based PII detection runs locally without sending raw sensitive data to an external API.
- [ ] **Semantic prompt-injection / jailbreak classifier:** Plug a lightweight classifier (e.g. Llama Guard, DeBERTa prompt-injection model, or a fast LLM-as-a-Judge call) as a Layer 2 `CallAdvisor` that runs only after Layer 1 passes.
- [ ] **Configurable fail-open / fail-closed policy & latency budget:** Add timeout and fallback settings (`gateway.guardrails.semantic.*`) so compliance-critical routes fail closed while keeping latency predictable.
- [ ] **Verify Checkpoint:** Demonstrate that obfuscated PII (e.g. spelled-out CPF/email) and indirect prompt-injection attacks bypassed by regex are caught, redacted/blocked, and recorded in `governance_audit_log`.
> **Note (lightweight alternative for resource-constrained hosts):** Instead of running local ML/NER containers, Layer 2 semantic checks (indirect prompt injection, jailbreaks, and company policy rules) can use an **LLM-as-a-Judge** call against a fast cloud model (e.g., `gemini-2.5-flash` with a strict policy system prompt and JSON output) after Layer 1 regex filters run locally. Keep in mind the privacy trade-off for PII: detecting raw PII via an external API still sends the text off-host, so local NER (Presidio) remains preferable when strict data residency is required.
