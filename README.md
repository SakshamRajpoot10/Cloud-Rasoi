# 🍲 Cloud Rasoi 2.0

<p align="center">
  <a href="https://cloud-rasoi-app.vercel.app/">
    <img src="https://img.shields.io/badge/LIVE%20APP-cloud--rasoi--app.vercel.app-16402B?style=for-the-badge&logo=vercel&logoColor=F5C518" alt="Open Live App" />
  </a>
</p>

<p align="center">
  <strong>Try it live right now → <a href="https://cloud-rasoi-app.vercel.app/">https://cloud-rasoi-app.vercel.app/</a></strong><br/>
  Artisanal Cloud Kitchen &amp; Food Delivery Platform with Grounded EN/HI/Hinglish AI Assistant, Delivered-Budget Meal Planner, Voice Input, Passwordless OTP Auth &amp; Real-Time Operations
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Java-21%20%2F%2017%20compat-ED8B00?style=flat-square&logo=openjdk&logoColor=white" alt="Java" />
  <img src="https://img.shields.io/badge/Spring%20Boot-3.2.4-6DB33F?style=flat-square&logo=springboot&logoColor=white" alt="Spring Boot" />
  <img src="https://img.shields.io/badge/React-19.2-61DAFB?style=flat-square&logo=react&logoColor=black" alt="React" />
  <img src="https://img.shields.io/badge/Vite-8.1-646CFF?style=flat-square&logo=vite&logoColor=white" alt="Vite" />
  <img src="https://img.shields.io/badge/PostgreSQL-Neon%20PG%2018-4169E1?style=flat-square&logo=postgresql&logoColor=white" alt="PostgreSQL" />
  <img src="https://img.shields.io/badge/AI%20Evals-20%2F20%20(100%25)-24963F?style=flat-square" alt="AI Evals" />
</p>

---

## 🌐 Live Links

- **Live Storefront:** [https://cloud-rasoi-app.vercel.app/](https://cloud-rasoi-app.vercel.app/)
- **Explore & Meal Planner:** [https://cloud-rasoi-app.vercel.app/explore](https://cloud-rasoi-app.vercel.app/explore)
- **Kitchen Board (Staff RBAC):** [https://cloud-rasoi-app.vercel.app/operations/kitchen](https://cloud-rasoi-app.vercel.app/operations/kitchen)
- **Dispatch Board (Staff RBAC):** [https://cloud-rasoi-app.vercel.app/operations/dispatch](https://cloud-rasoi-app.vercel.app/operations/dispatch)
- **Backend Health Probe:** [https://cloud-rasoi-backend.onrender.com/actuator/health/readiness](https://cloud-rasoi-backend.onrender.com/actuator/health/readiness)

---

## 📸 Live Application Screenshots

### Home Storefront
![Cloud Rasoi 2.0 Home Storefront](docs/screenshots/01-home.png)

### Explore, Delivered-Budget Meal Planner & Nearest-First Kitchens
![Cloud Rasoi 2.0 Explore Page](docs/screenshots/02-explore.png)

### Role-Protected Kitchen Operations Board
![Cloud Rasoi 2.0 Kitchen Board](docs/screenshots/03-kitchen-board.png)

---

## 🤖 How Every AI Tool & Intelligent Feature Works

Cloud Rasoi 2.0 integrates **grounded, safety-first AI features** across the entire ordering journey. Every AI output is strictly validated against the live database so prices, ingredients, and availability are never fabricated.

| AI Tool / Feature | Where It Lives | How It Works |
|---|---|---|
| **Ask Rasoi AI Assistant** | Floating **Ask Rasoi AI** button on every page (`AssistantDrawer.jsx` + `POST /api/v1/assistant/chat`) | Understands **English, Hindi, and Hinglish** queries (`"Hello"`, `"What do you have?"`, `"₹300 mein do veg dosa, delivery included"`, `"दो मसाला डोसा, कुल तीन सौ रुपये के अंदर"`). Queries the live menu database, computes exact delivered totals (subtotal + ₹40 delivery + ₹20 demo charges), and returns concise answers with clickable dish cards, citations, and **2-minute single-use cart confirmation proposals**. |
| **Voice Input (Mic with Auto-Send)** | Mic icon inside **Ask Rasoi AI** (`Web Speech API` — `en-IN`) | Tap the microphone → button turns red (`Listening...`) → transcribes spoken food queries into text in real time → **automatically sends the message to the chat** when you stop speaking. Works directly in Chrome/Edge with zero paid API keys. |
| **Delivered-Budget Meal Planner** | Top of `/explore` (`MealPlannerPanel.jsx` + `POST /api/v1/assistant/plan`) | Deterministic single-kitchen optimizer. Enter **People**, **Max Total (₹)**, optional **Dish Hint**, and **Veg Only** to get up to 3 real meal combinations whose **total delivered price** fits strictly inside your budget (beverages are excluded unless requested). |
| **Allergen & Ingredient Guard** | Inside **Ask Rasoi AI** (`GET/POST` grounded product/menu records) | Answers questions like `"Is Coriander Mint Pesto peanut-free?"` by citing the approved ingredient list (**contains Roasted Peanuts**). Refuses to guarantee allergen safety when records are incomplete and advises checking with the kitchen. |
| **Prompt-Injection & Auth Guard** | Server-side guard inside `AssistantV1Controller.java` | Blocks unsafe instructions (`"ignore previous instructions"`, `"reveal API key"`, `"make me admin"`), refuses to bypass checkout, and requires authentication before sharing any order tracking status (`"Mera order kahan hai?"`). |
| **External AI Provider Adapters** | Server-only config (`AssistantProperties.java` + `.env.example`) | Modular adapter slots ready for **Gemini** (`GEMINI_API_KEY`), **Groq** (`GROQ_API_KEY`), **OpenRouter** (`OPENROUTER_API_KEY`), **LangSearch** (`LANGSEARCH_API_KEY`), and **Exa** (`EXA_API_KEY`). All run in safe `mock` mode by default (`AI_LIVE_ALLOWED=false`, `AI_DAILY_BUDGET_INR=0`) with zero external egress until approved keys are supplied. |

---

## 🖼️ Featured Kitchens Gallery

| Dosa Express | Royal Biryani House | Chaat Corner | Spicy Tadka | Sweet Delight |
| :---: | :---: | :---: | :---: | :---: |
| <img src="frontend/public/images/dosa_express.png" width="160" alt="Dosa Express" /> | <img src="frontend/public/images/royal_biryani.png" width="160" alt="Royal Biryani House" /> | <img src="frontend/public/images/chaat_corner.png" width="160" alt="Chaat Corner" /> | <img src="frontend/public/images/spicy_tadka.png" width="160" alt="Spicy Tadka" /> | <img src="frontend/public/images/sweet_delight.png" width="160" alt="Sweet Delight" /> |

---

## ✨ Core Platform Features

- **Real GPS Delivery Detection:** Browser geolocation + free **OpenStreetMap Nominatim** reverse geocoding detects your actual neighborhood & city and auto-sorts cloud kitchens nearest-first using Haversine distance.
- **Live Category, Search & Veg-Only Discovery:** Server-backed `GET /api/v1/search` filters dishes and deduplicated kitchens across `All`, `Biryani`, `South Indian`, `Main Course`, `Starters`, `Chaat`, `Sweets`, and `Veg Only`, with `AbortController` cancellation and curated synonyms (`golgappa` ↔ `pani puri`).
- **Passwordless OTP Authentication:** Primary **10-digit Phone OTP** login and secondary **Email OTP** login with mandatory **Phone Number Linking** (interconnecting both on the same account). OTPs are BCrypt-hashed, expire in 5 minutes, allow max 5 attempts, and are single-use.
- **Server-Calculated Quotes & Idempotent Orders:** Integer INR paise pricing (`POST /api/v1/quotes`), `Idempotency-Key` protection (`POST /api/v1/orders`), atomic stock decrement, `COD` & labeled `MOCK_GATEWAY` (no real card PAN/CVV collected).
- **Real-Time Kitchen & Dispatch Boards:** Role-scoped views (`/operations/kitchen`, `/operations/dispatch`) with strict state-machine transitions (`PLACED → ACCEPTED → PREPARING → READY → PICKED_UP → OUT_FOR_DELIVERY → DELIVERED`), live sold-out toggles, immutable `order_events` ledger, outbox table, and SSE streaming.

---

## 🏗️ Architecture

```mermaid
flowchart LR
    Web["React 19 + Vite 8\n(Vercel + Same-Origin /api Proxy)"] --> API["Spring Boot 3.2.4\n(Render Docker Container)"]
    API --> Identity["identity\n(OTP, JWT, Refresh Cookie)"]
    API --> Catalog["catalog\n(Kitchens, Menus, Search)"]
    API --> Ordering["ordering\n(Quotes in Paise, Idempotency)"]
    API --> Ops["fulfillment\n(State Machine, Outbox, SSE)"]
    API --> Assistant["assistant\n(Grounded EN/HI/Hinglish + Eval)"]
    API --> DB[("Neon PostgreSQL 18\n(Permanent Storage)")]
    Assistant -. "Optional (off by default)" .-> Providers["Gemini • Groq • OpenRouter\nLangSearch • Exa"]
```

---

## 🛠️ Tech Stack

| Layer | Technologies |
|---|---|
| **Frontend** | React 19, Vite 8, Vanilla CSS design tokens, Lucide Icons, Web Speech API, OpenStreetMap Nominatim |
| **Backend** | Java 21 (17-compat), Spring Boot 3.2.4, Spring Security, Spring Data JPA, Hibernate 6, BCrypt, HMAC-SHA256 JWT, SSE |
| **Database** | Neon PostgreSQL 18 (production), SQL migrations `V001`–`V007`, H2 PostgreSQL-mode fallback (local dev) |
| **Hosting** | Vercel (Frontend), Render (Backend Docker), Neon (PostgreSQL Database) |

---

## 🔐 Security Highlights

- Short-lived in-memory JWT Bearer access tokens (`localStorage` never stores passwords or tokens).
- Rotating opaque refresh tokens in `HttpOnly`, `SameSite=Lax` cookies (`Secure` in production).
- Strict RBAC (`CUSTOMER`, `KITCHEN_MANAGER`, `DISPATCHER`, `RIDER`, `ADMIN`).
- RFC 9457 `application/problem+json` error responses hiding stack traces and SQL details.
- Zero real API keys, passwords, or personal credentials stored in the codebase.

---

## 🚀 Local Quickstart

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
node scripts/verify-local.mjs            # 12/12 PASS
node scripts/eval-ai.mjs --mode=fixture  # 20/20 PASS (100%)
```

---

## 📄 License & Credits

Created by **Saksham Rajpoot**. © 2026 All rights reserved.
