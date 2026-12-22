# 🍲 Cloud Rasoi 2.0

<p align="center">
  <strong>Artisanal Cloud Kitchen & Food Delivery Platform with Grounded EN/HI/Hinglish AI Assistant, Passwordless OTP Auth & Real-Time Operations</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Java-21%20%2F%2017%20compat-ED8B00?style=flat-square&logo=openjdk&logoColor=white" alt="Java" />
  <img src="https://img.shields.io/badge/Spring%20Boot-3.2.4-6DB33F?style=flat-square&logo=springboot&logoColor=white" alt="Spring Boot" />
  <img src="https://img.shields.io/badge/React-19.2-61DAFB?style=flat-square&logo=react&logoColor=black" alt="React" />
  <img src="https://img.shields.io/badge/Vite-8.1-646CFF?style=flat-square&logo=vite&logoColor=white" alt="Vite" />
  <img src="https://img.shields.io/badge/PostgreSQL-pgvector%20ready-4169E1?style=flat-square&logo=postgresql&logoColor=white" alt="PostgreSQL" />
  <img src="https://img.shields.io/badge/Security-BCrypt%20%7C%20JWT%20%7C%20OTP-16402B?style=flat-square" alt="Security" />
  <img src="https://img.shields.io/badge/AI%20Evals-20%2F20%20(100%25)-24963F?style=flat-square" alt="AI Evals" />
</p>

> Created by **Saksham Rajpoot** ([@SakshamRajpoot10](https://github.com/SakshamRajpoot10))  
> **Live Storefront:** [cloud-rasoi-nine.vercel.app](https://cloud-rasoi-nine.vercel.app) • **Backend API:** [cloud-rasoi-backend.onrender.com](https://cloud-rasoi-backend.onrender.com/actuator/health/readiness)

---

## 🖼️ Showcase Gallery

| Dosa Express | Royal Biryani House | Chaat Corner | Spicy Tadka | Sweet Delight |
| :---: | :---: | :---: | :---: | :---: |
| <img src="frontend/public/images/dosa_express.png" width="160" alt="Dosa Express" /> | <img src="frontend/public/images/royal_biryani.png" width="160" alt="Royal Biryani House" /> | <img src="frontend/public/images/chaat_corner.png" width="160" alt="Chaat Corner" /> | <img src="frontend/public/images/spicy_tadka.png" width="160" alt="Spicy Tadka" /> | <img src="frontend/public/images/sweet_delight.png" width="160" alt="Sweet Delight" /> |

---

## ✨ Key Highlights

- **Real GPS Delivery Detection:** Browser geolocation + free OpenStreetMap Nominatim reverse geocoding detects the customer's actual neighborhood & city, auto-sorting cloud kitchens nearest-first by Haversine distance.
- **Delivered-Budget Meal Planner:** Deterministic single-kitchen optimizer for *N* people within a total delivered budget (subtotal + delivery + demo charges), positioned right at the top of Explore.
- **Live Category, Dish & Veg-Only Discovery:** Server-backed `GET /api/v1/search` filters real dishes and deduplicated kitchens dynamically across `All`, `Biryani`, `South Indian`, `Main Course`, `Starters`, `Chaat`, `Sweets`, and `Veg Only`, with `AbortController` cancellation and curated synonyms (`golgappa` ↔ `pani puri`).
- **Passwordless OTP Authentication (Swiggy/Zomato Style):**
  - **Primary:** 10-digit Phone Number → 6-digit OTP login (BCrypt-hashed, 5-min expiry, max 5 attempts, single-use).
  - **Secondary:** Email ID → OTP login → automatically prompts to **link & verify a mandatory phone number**, interconnecting both on the same database account.
  - **Honest Local Preview:** Generates cryptographically random OTPs in local dev mode (`dev-preview: true`), strictly disabled in production (`dev-preview: false`) where an SMS/Email provider (Twilio/MSG91/Resend) plugs in cleanly.
- **Transactional Quotes & Idempotent Orders:** Integer INR paise arithmetic on the server (`POST /api/v1/quotes`), `Idempotency-Key` enforcement on `POST /api/v1/orders`, atomic stock checks, `COD` & clearly labeled `MOCK_GATEWAY` (zero card PAN/CVV collection).
- **Real-Time Kitchen & Dispatch Operations:** Role-scoped boards (`/operations/kitchen`, `/operations/dispatch`) with strict state-machine transitions (`PLACED → ACCEPTED → PREPARING → READY → PICKED_UP → OUT_FOR_DELIVERY → DELIVERED`), live menu sold-out toggles, immutable `order_events` ledger, outbox table, and SSE streaming.
- **Grounded EN/HI/Hinglish AI Assistant + Voice Input:**
  - Floating **Ask Rasoi AI** drawer supporting English, Hindi, and Hinglish.
  - Real **Browser Web Speech API** microphone with live transcription and **auto-send**.
  - Short, concise answers grounded in live DB menus, approved allergen records (e.g., `Coriander Mint Pesto` explicitly cites **Roasted Peanuts**), auth-gated order tracking, prompt-injection refusal, and expiring 2-minute single-use cart proposals.
  - **Mock-by-default safety:** Zero external API calls or paid spend unless rotated keys are explicitly provided (`AI_LIVE_ALLOWED=false`).

---

## 🏗️ Architecture

```mermaid
flowchart LR
    Web["React 19 + Vite 8\n(Same-Origin /api Proxy)"] --> API["Spring Boot 3.2.4\nSecurity + REST + SSE"]
    API --> Identity["identity\n(OTP, JWT, Refresh Cookie)"]
    API --> Catalog["catalog\n(Kitchens, Menus, Search)"]
    API --> Ordering["ordering\n(Quotes in Paise, Idempotency)"]
    API --> Ops["fulfillment\n(State Machine, Outbox, SSE)"]
    API --> Assistant["assistant\n(Grounded EN/HI/Hinglish + Eval)"]
    API --> DB[("PostgreSQL 16 + pgvector\n(H2 PG-mode local fallback)")]
    Assistant -. "Optional (off by default)" .-> Providers["Gemini • Groq • OpenRouter\nLangSearch • Exa"]
```

---

## 🛠️ Tech Stack

| Layer | Technologies |
|---|---|
| **Frontend** | React 19, Vite 8, Vanilla CSS design tokens, Lucide Icons, Web Speech API, OpenStreetMap Nominatim |
| **Backend** | Java 17/21/25 compatible, Spring Boot 3.2.4, Spring Security, Spring Data JPA, Hibernate 6, BCrypt, HMAC-SHA256 JWT, SSE |
| **Database** | PostgreSQL 16 + `pgvector` (`db/migration/V001`–`V007`), persistent H2 PostgreSQL-mode local profile |
| **AI & Evals** | Grounded lexical/synonym retrieval, deterministic meal optimizer, `evals/cloud-rasoi/cases.jsonl`, provider adapter contracts |
| **Deployment Ready** | Docker (multi-stage non-root), `compose.yaml`, `render.yaml`, `frontend/vercel.json`, `.env.example` |

---

## 🔐 Security Highlights

- Short-lived in-memory JWT Bearer access tokens (`localStorage` never stores passwords or tokens; legacy `localStorage.user` purged automatically on startup).
- Rotating opaque refresh tokens stored in `HttpOnly`, `SameSite=Lax` cookies (`Secure` in `prod`).
- Strict role-based access control (`CUSTOMER`, `KITCHEN_MANAGER`, `DISPATCHER`, `RIDER`, `ADMIN`).
- RFC 9457 `application/problem+json` error responses hiding stack traces and raw SQL.
- H2 console disabled in both `local` and `prod` profiles; `prod` profile fails closed without PostgreSQL.
- Exact allowed-origin CORS and security headers (`X-Content-Type-Options`, `X-Frame-Options: DENY`, `Referrer-Policy`).

---

## 📡 Core API Endpoints (`/api/v1`)

| Method & Path | Purpose |
|---|---|
| `POST /auth/otp/request` | Issue 6-digit OTP challenge (`PHONE` / `EMAIL` / `LINK_PHONE` / `RECOVERY`) |
| `POST /auth/otp/verify` | Verify OTP, sign in passwordlessly, or link phone to email account |
| `POST /auth/refresh` / `POST /auth/logout` | Rotate or revoke `HttpOnly` refresh session |
| `GET /me`, `GET/POST/DELETE /me/addresses` | Authenticated profile & address CRUD |
| `GET /kitchens`, `GET /kitchens/{id}/menu` | Live kitchens & menus with paise pricing and allergen status |
| `GET /search?q=&category=&diet=&zone=` | Combined dish & deduplicated kitchen search with synonyms |
| `POST /quotes` | Server-calculated expiring quote in integer INR paise |
| `POST /orders` | Atomic idempotent order creation (`Idempotency-Key` required) |
| `POST /orders/{id}/transitions` | Role-checked order lifecycle state transitions |
| `GET /orders/{id}/events` | Authorized SSE stream of immutable order events |
| `GET /operations/orders` | Scoped kitchen, dispatch, and courier queue |
| `POST /assistant/chat` | Grounded EN/HI/Hinglish assistant (JSON or AI SDK UI stream) |
| `POST /assistant/plan` | Deterministic delivered-budget meal planner |
| `POST /assistant/proposals/{id}/confirm` | Single-use expiring cart proposal confirmation |
| `GET /actuator/health/readiness` | Liveness & DB readiness probe |

---

## 🚀 Local Quickstart

### Prerequisites
- **Node.js** `>=22.12.0` (tested on `v24.15.0`)
- **JDK** `17+` (tested on Oracle JDK 25 with javac release 17)
- **Optional:** Docker Desktop for PostgreSQL + `pgvector` (`compose.yaml`)

### One-Command Launch
- **Windows:** `.\run_project.bat`
- **macOS / Linux:** `bash ./run_project.sh`

### Manual Launch
```bash
# Terminal 1 — Backend (http://127.0.0.1:8080)
cd backend
SPRING_PROFILES_ACTIVE=local ./mvnw -o spring-boot:run

# Terminal 2 — Frontend (http://localhost:5173)
cd frontend
npm ci
npm run dev -- --host localhost --port 5173 --strictPort
```

### Verification & AI Evals
```bash
node scripts/verify-local.mjs        # 12/12 PASS
node scripts/eval-ai.mjs --mode=fixture  # 20/20 PASS (100%)
```

Local staff demo accounts are generated automatically on first local boot in `.local/demo-accounts.json` (gitignored).

---

## 🔌 External AI Provider Readiness

All 5 external provider adapters are wired via `.env.example` and `AssistantProperties.java` in **safe mock mode** (`AI_LIVE_ALLOWED=false`, `AI_DAILY_BUDGET_INR=0`):

1. **Gemini (`GEMINI_API_KEY`)** — LLM chat, `gemini-embedding-2`, menu drafts
2. **Groq (`GROQ_API_KEY`)** — Low-latency chat & `whisper-large-v3-turbo` STT (Browser Web Speech API runs live for free today)
3. **OpenRouter (`OPENROUTER_API_KEY`)** — Model benchmarking / optional fallback
4. **LangSearch (`LANGSEARCH_API_KEY`)** — Optional public culinary search
5. **Exa (`EXA_API_KEY`)** — Curated semantic web research for editors

---

## ☁️ Production Deployment Architecture

- **Database:** Aiven PostgreSQL 16 (`sslmode=verify-full`) with migrations `V001`–`V007` and optional `CREATE EXTENSION IF NOT EXISTS vector;`
- **Backend:** Render Web Service (`render.yaml`, Docker root context, health check `/actuator/health/readiness`, `SPRING_PROFILES_ACTIVE=prod`)
- **Frontend:** Vercel (`frontend/vercel.json`, root `frontend`, build `npm run build`, output `dist`)

---

## 📝 Documentation

- [Baseline Audit](docs/upgrade/baseline.md)
- [Architecture Decisions (ADRs)](docs/upgrade/decisions.md)
- [Feature Parity Matrix](docs/upgrade/parity.md)
- [Implementation Progress](docs/upgrade/progress.md)
- [OpenAPI 3.1 Spec](docs/api/openapi.yaml)

---

## 📄 License & Attribution

© 2026 **Saksham Rajpoot**. All rights reserved.
