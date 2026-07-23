# NHCWash

Laundry / pressing order-management application. Monorepo with two independent apps:

- **`backend/`** — Spring Boot REST API (Java 21, Maven), MySQL, Spring Security + JWT, Stripe.
- **`frontend/`** — React 18 + Vite + TypeScript SPA.

The frontend talks to the backend over REST; there is no shared build.

## Prerequisites

- **JDK 21 — mandatory.** The build targets Java 21 and fails on JDK 17 with `release version 21 not supported`. Point `JAVA_HOME` at a JDK 21 before building.
- **Node.js** (18+) and **npm**.
- **MySQL** reachable on `localhost:3306`, with a database named `nhcwash`.

## Configuration

Both apps read configuration from a local `.env` file. Copy the provided templates and fill in the values — **never commit a real `.env`**:

```bash
cp backend/.env.example backend/.env
cp frontend/.env.example frontend/.env
```

**Backend** (`backend/.env`) — variable names (see `backend/.env.example` for details):

- `SPRING_PROFILES_ACTIVE` — leave empty for `dev` (seeds a test catalogue and staff accounts); use `prod` in production.
- `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` — MySQL connection. Empty values fall back to local dev defaults (`localhost:3306/nhcwash`).
- `JWT_SECRET` — **required in all environments.** There is no default; the application refuses to start without it. Generate one with `openssl rand -base64 48`.
- `STRIPE_API_KEY`, `STRIPE_WEBHOOK_SECRET` — optional; payment features stay disabled while empty.
- `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_HOST`, `MAIL_PORT` — optional; outbound mail is a no-op while unset.

**Frontend** (`frontend/.env`):

- `VITE_API_BASE_URL` — the backend API base, e.g. `http://localhost:8080/api`. Required; API calls throw at startup without it.

## Running

**Backend** (starts on `http://localhost:8080`):

```bash
cd backend
./mvnw spring-boot:run
```

> The first Maven command needs network access to download dependencies. Once cached, subsequent builds/tests work offline (`./mvnw -o ...`).

**Frontend** (Vite dev server, default `http://localhost:5173`):

```bash
cd frontend
npm install
npm run dev
```

Start the backend (and MySQL) first, then the frontend.

## Tests

- Backend: `cd backend && ./mvnw test`
- Frontend: `cd frontend && npm run test`
