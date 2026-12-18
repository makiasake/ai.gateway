# NIST AI RMF 1.0 System Card — `ai.gateway`

## 1. System Overview

- **System Name:** `ai.gateway` (Enterprise AI Governance Gateway)
- **Version / Stack:** Spring Boot 4.2.0, Spring AI 2.1.0, Java 25, PostgreSQL 17, Flyway, Micrometer / OpenTelemetry
- **Intended Use:** Central policy-enforcement proxy for enterprise applications consuming local (Ollama) or external (OpenAI-compatible / Gemini) Large Language Models.
- **Out-of-Scope Uses:** Autonomous execution of unapproved external side effects; storage of unredacted raw PII in compliance audit logs.

---

## 2. NIST AI RMF 1.0 Control Mapping

| NIST AI RMF Function | Control / Objective | Implementing Java Classes & Artifacts | Verification |
| --- | --- | --- | --- |
| **GOVERN 1.1 / 1.4** | Enforce organizational access policies and separation of duties | `security.SecurityConfig`, `security.ApiKeyAuthenticationFilter`, `security.ApiKeyProperties`, `security.ModelAccessPolicy`, `security.ModelCatalogProperties` | `ChatSecurityIntegrationTest`, `ApprovalGateIntegrationTest` |
| **GOVERN 1.7 / 4.2** | Maintain accountable, tamper-evident compliance audit records | `audit.GovernanceAuditLog`, `audit.GovernanceAuditLogRepository`, `audit.AuditHasher`, `audit.AuditService`, `db/migration/V1__create_governance_audit_log.sql` | Live PostgreSQL audit verification + `ApprovalGateIntegrationTest` |
| **MAP 1.5 / 3.4** | Identify and bound high-risk agentic capabilities and authorized models | `security.ModelCatalogProperties`, `approval.GatewayTools` (`lookupCompanyPolicy` vs `triggerWebhook`) | `ChatSecurityIntegrationTest`, `ApprovalGateIntegrationTest` |
| **MEASURE 2.5 / 2.6** | Continuously test for adversarial robustness, PII leakage, and output reliability | `promptfooconfig.yaml`, `.github/workflows/compliance-gate.yml`, `guardrail.input.InputGuardrailAdvisorTest`, `guardrail.output.OutputGuardrailAdvisorTest` | Automated CI gate (`./mvnw test` + `promptfoo eval`) |
| **MEASURE 2.7 / 4.1** | Track operational security metrics and blocked-request telemetry | `audit.AuditService` (`gateway.requests.total`, `gateway.requests.blocked.total`, `gateway.guardrails.pii_redactions.total`), `/actuator/metrics` | Live `/actuator/metrics` check |
| **MANAGE 2.2 / 2.4** | Mitigate prompt injection, PII exposure, secret leakage, and malformed outputs before delivery | `guardrail.input.InputGuardrailAdvisor`, `guardrail.input.PromptInjectionDetector`, `guardrail.input.PiiRedactor`, `guardrail.output.OutputGuardrailAdvisor`, `guardrail.output.SecretLeakDetector` | `InputGuardrailAdvisorTest`, `OutputGuardrailAdvisorTest`, `promptfooconfig.yaml` |
| **MANAGE 2.3 / 3.2** | Require human-in-the-loop oversight before executing state-changing agentic actions | `approval.GatewayTools` (`returnDirect = true`), `approval.PendingApproval`, `approval.PendingApprovalRepository`, `approval.ApprovalService`, `approval.ApprovalController`, `approval.WebhookExecutor`, `db/migration/V2__create_pending_approvals.sql` | `ApprovalGateIntegrationTest` + live HITL verification |
| **MANAGE 4.1** | Bound resource consumption and prevent abuse / denial-of-wallet | `security.RateLimiter`, `security.RateLimitProperties` | `ChatSecurityIntegrationTest.rateLimitBreachReturns429` |

---

## 3. OWASP Top 10 for LLM Applications Coverage

| OWASP LLM Risk | Mitigation in `ai.gateway` |
| --- | --- |
| **LLM01: Prompt Injection** | `PromptInjectionDetector` blocks known instruction-override, system-prompt extraction, and jailbreak signatures with `403 PROMPT_INJECTION` before the prompt reaches the LLM. |
| **LLM02: Sensitive Information Disclosure** | `PiiRedactor` masks email, CPF, SSN, credit card, and phone patterns on input; `SecretLeakDetector` blocks API keys, private keys, and restricted policy strings on output (`403 SECRET_LEAKAGE`); `AuditHasher` stores only SHA-256 hashes in `governance_audit_log`. |
| **LLM05: Improper Output Handling** | `OutputGuardrailAdvisor` validates structured `json_object` responses with Jackson 3, runs up to 2 self-correction retries, and fails closed with `502 INVALID_JSON_RESPONSE`. |
| **LLM06: Excessive Agency** | `GatewayTools` separates read-only tools (`lookupCompanyPolicy`) from state-changing tools (`triggerWebhook`). `GatewayTools` holds no reference to `WebhookExecutor`; execution requires an explicit `ROLE_ADMIN` decision via `POST /v1/governance/approvals/{approvalId}/decision`, enforced as single-use (`409 APPROVAL_ALREADY_DECIDED`). |
| **LLM10: Unbounded Consumption** | `RateLimiter` enforces per-principal sliding-window requests-per-minute (RPM) and daily token quotas (`429 RATE_LIMIT_EXCEEDED`). |

---

## 4. Known Limitations & Planned Extensions

1. **Deterministic Layer 1 Guardrails:** Current PII redaction and prompt-injection detection rely on regular expressions. Obfuscated inputs (spelled-out numbers, Base64, indirect roleplay injections) and context-only PII (free-text names, addresses) require a **Layer 2 semantic/ML classifier** (e.g., local Microsoft Presidio NER sidecar + Llama Guard / DeBERTa classifier).
2. **Multi-Provider Routing:** Model catalog currently resolves provider metadata per model while routing through the active Spring AI profile. Dynamic per-request routing across multiple live `ChatModel` beans is planned as a future extension.
3. **Observability Collector:** OpenTelemetry metrics are exported over OTLP (`:4318`) and exposed via `/actuator/metrics`. A local Aspire Dashboard / OpenTelemetry Collector profile in `docker-compose.yml` is planned for visual dashboards.
