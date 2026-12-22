# Cloud Rasoi 2.0 — Baseline Audit

**Recorded:** 2026-12-22  
**Base Commit:** `95b6a1ea6a930f33bdf38068e1b30ec55cbca50b` (`main`)  
**Remote:** `https://github.com/SakshamRajpoot10/Cloud-Rasoi.git`  
**Owner:** Saksham Rajpoot

## Environment Snapshot

| Component | Detected Value | Notes |
|---|---|---|
| OS | Windows 11 (amd64) | PowerShell 5.1 shell |
| JDK | Oracle JDK 25 (`C:\Program Files\Java\jdk-25`) | Compiles source/target release 17 cleanly |
| Maven | Wrapper 3.9.6 (`backend/mvnw.cmd`) | Core Spring Boot 3.2.4 deps cached offline; `maven-surefire-plugin:3.1.2` POM not cached offline |
| Node.js | `v24.15.0` | Compatible with Vite 8.1.0 (`^20.19.0 \|\| >=22.12.0`) |
| Docker | Not installed in current shell PATH | `compose.yaml` provided for PostgreSQL + pgvector |
| Ports 8080 / 5173 / 5432 | Free | Verified via `netstat` |

## Git Branch Status

- Working tree was clean at `95b6a1ea6a930f33bdf38068e1b30ec55cbca50b`.
- Creating branch `feat/cloud-rasoi-v2-local` hit a sandbox filesystem lock restriction inside `.git/refs/heads/`. Original `main` branch ref was NOT modified or reset. Run `git checkout -b feat/cloud-rasoi-v2-local` outside the sandbox to commit these changes on the dedicated branch before any Gate B action.

## Baseline Build Results

- **Frontend (`npm run lint`)**: Passed with 0 errors and 12 warnings (unused Lucide imports, unused `products`/`contactError`, `useEffect` missing deps).
- **Frontend (`npm run build`)**: Passed in 927ms (`dist/assets/index-vwCq_4um.css` 52.96 kB, `dist/assets/index-BPJ4joDB.js` 272.68 kB).
- **Backend (`mvnw.cmd -o clean verify`)**: Compiled 37 Java source files cleanly with javac release 17. Test phase stopped in offline mode because `maven-surefire-plugin:3.1.2` POM is not present in local `.m2`.

## Verified Seed Counts (`backend/src/main/resources/data.sql`)

- Products: 4 (Signature Mango Chutney, Spicy Garlic Tadka Spread, Coriander Mint Pesto [lists Roasted Peanuts], Creamy Cashew Makhani Spread)
- Recipes: 3
- Restaurants: 10 (including Dosa Express at Indiranagar, Bangalore)
- Menu items: 37 (30 veg, 7 non-veg, 6 names containing `biryani`)
- Demo user: 1 (plaintext password quarantined; replaced by BCrypt local fixtures)
- Demo addresses: 3

## Reproduced P0/P1 Findings

1. **P0 Security (`SecurityConfig.java`, `AuthController.java`, `User.java`)**: Permit-all rules exposed `/api/orders/**`, `/api/users/**`, `/api/auth/**`; plaintext password storage; entity serialization returned passwords.
2. **P0 Browser Identity (`App.jsx`)**: Stored full returned user object in `localStorage.user` and trusted client-supplied `userId`.
3. **P0 Database Config (`application.yml`, `render.yaml`)**: In-memory H2, open H2 console (`web-allow-others: true`), `ddl-auto: update`, `sql.init.mode: always`, verbose SQL logging.
4. **P0 Checkout & Payments (`OrderController.java`, `App.jsx`)**: Client supplied prices and `userId`; card PAN/CVV fields and fixed ₹250 UPI QR; simulated payment processors unconditionally returned success.
5. **P0 Fulfillment (`OrderController.java`)**: Arbitrary status PUT endpoint; controller thread pool auto-advanced orders every 8 seconds and marked COD as paid without courier confirmation.
6. **P1 Discovery & Filtering (`App.jsx`)**: Localhost fallback, hardcoded data mixing, heuristic cuisine filtering.
7. **P1 Reorder & Newsletter (`App.jsx`)**: Reorder forced veg and qty 1; newsletter showed success on failure.
8. **P1 Location (`UserAddressController.java`)**: Random lat/lng generation when coordinates were omitted.
9. **P1 Error Handling (`GlobalExceptionHandler.java`)**: Returned raw `ex.getMessage()` on 500 responses.
