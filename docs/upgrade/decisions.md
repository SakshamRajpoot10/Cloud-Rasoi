# Cloud Rasoi 2.0 — Architecture Decisions

## ADR-001: Keep React 19 + Vite 8 & Modularize Feature Folders
- **Decision**: Retain React 19, Vite 8, vanilla CSS, and Lucide. Extract new features under `src/shared/` and `src/features/{discovery,assistant,operations}` with strict same-origin `/api/v1` proxying via Vite dev server.
- **Why**: Avoids unnecessary framework migration risk while eliminating the monolith bottlenecks and localhost fallback bugs.

## ADR-002: Single Spring Boot Deployable with Feature Boundaries
- **Decision**: Keep `com.palais.PalaisApplication` component scanning intact. Add modular packages: `identity`, `catalog`, `ordering`, `payment`, `fulfillment`, `support`, `assistant`, and `platform`.
- **Why**: Ensures clean separation of concerns, zero exposure of repositories to AI tools, and straightforward deployment on Render/Docker.

## ADR-003: Dual-Profile Persistence (PostgreSQL + pgvector for Prod, File H2-PG-Mode for Local Fallback)
- **Decision**: Ship complete PostgreSQL + pgvector migrations (`db/migration/V001`–`V007`) and `compose.yaml`. Because Docker is not installed on this workstation, the `local` profile defaults to persistent file-based H2 in PostgreSQL compatibility mode (`jdbc:h2:file:./data/cloud_rasoi_local;MODE=PostgreSQL`) with H2 console **disabled**. The `prod` profile strictly requires PostgreSQL with `ddl-auto=validate`, `sql.init.mode=never`, and zero H2 fallback.
- **Why**: Lets Saksham run and review a durable local stack immediately while guaranteeing fail-closed production safety.

## ADR-004: Integer INR Paise & Transactional Server Quotes
- **Decision**: All server-side quote and order calculations use integer INR `long` paise (`2 × 9000 + 4000 + 2000 = 24000` paise = ₹240 demo total). Client price fields are ignored.
- **Why**: Eliminates floating-point rounding drift and client-side price tampering.

## ADR-005: JWT Bearer In-Memory + Rotating HttpOnly Refresh Cookie + CSRF Bootstrap
- **Decision**: Short-lived HMAC-SHA256 JWT access tokens held in JS memory only (never `localStorage`), paired with opaque rotating refresh tokens in `HttpOnly`, `SameSite=Lax` cookies (`Secure` in prod) and `X-XSRF-TOKEN` protection. Legacy `localStorage.user` is purged on startup.
- **Why**: Protects against XSS token exfiltration and CSRF while supporting cross-tab session management.

## ADR-006: Mock-by-Default AI Providers & Grounded Lexical/Hybrid Retrieval
- **Decision**: Implement server-only adapter interfaces for Gemini, Groq, OpenRouter, LangSearch, and Exa with zero live egress by default (`AI_MODE=mock`, `AI_LIVE_ALLOWED=false`, `AI_DAILY_BUDGET_INR=0`). Pair with deterministic lexical + synonym retrieval (covering EN/HI/Hinglish and allergen records) and a bounded delivered-budget meal planner. All cart mutations require an expiring (2-min) single-use confirmation proposal.
- **Why**: Ensures the entire ordering journey works with AI disabled, prevents hallucinated prices or allergy guarantees, and eliminates credential leakage risk.
