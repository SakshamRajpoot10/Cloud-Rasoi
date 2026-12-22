# Cloud Rasoi 2.0 — Feature Parity Matrix

| Legacy Behavior | v2 Route / Feature | Status | Notes |
|---|---|---|---|
| Storefront hero, thali, story, featured dishes | `/` | Preserved & Upgraded | Cream/green/yellow palette retained; partner entry added |
| Browse & search kitchens | `/explore`, `GET /api/v1/kitchens`, `GET /api/v1/search` | Fixed | Indiranagar default discovers Dosa Express; AbortController cancels stale queries |
| Veg Only toggle | Derived from `menu_items.is_veg` | Fixed | No cuisine-name heuristics |
| Menu view & cart | `/kitchen/:id`, single-kitchen cart | Upgraded | Explicit keep/switch prompt on cross-kitchen add |
| Checkout & payment | `POST /api/v1/quotes`, `POST /api/v1/orders` | Fixed | Server paise quote, `Idempotency-Key`, COD + labeled Mock Gateway; card PAN/CVV & fixed QR removed |
| Order history & reorder | `/orders`, `GET /api/v1/me/orders` | Fixed | Preserves quantities, veg/non-veg status, and checks live availability |
| Live order tracking | `GET /api/v1/orders/{id}/events` (SSE + polling) | Upgraded | Real operator transitions replace 8s auto-advance thread |
| Kitchen & Dispatch boards | `/operations/kitchen`, `/operations/dispatch` | New | Role-scoped order queue, transitions, sold-out toggle, daily summary |
| Delivered-budget meal planner | `POST /api/v1/assistant/plan` & UI panel | New | Deterministic bounded optimizer for N people |
| Bilingual Food Assistant | `POST /api/v1/assistant/chat`, proposals | New | EN/HI/Hinglish, cited evidence, 2-min single-use cart proposal, AI-off fallback |
| Products, Recipes & Share | `GET /api/v1/products`, `GET /api/v1/recipes` | Preserved & Upgraded | Verified ingredients, Web Share / copy-link fallback |
| Newsletter & Contact | `POST /api/v1/newsletter/subscribe`, `POST /api/v1/contact` | Fixed | Honest persistence status; retains input on error |
