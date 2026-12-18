# 🦖 JackZilla

JackZilla is a full-stack fitness platform with a built-in AI coach. Track workouts and personal records, get AI-generated training plans, and receive proactive coaching when your progress stalls — all in a sleek, mobile-first app.

> **Status:** ✅ **v1 is feature-complete.** Auth and onboarding, workout tracking, personal records, the AI coach (with its three sub-agents), stagnation detection, and the home dashboard are all built and working end-to-end. The only thing left is **deployment**. v2 features (below) come after that.

---

## 💡 Why I Built This

Whenever I'm in the gym and want to ask Claude or ChatGPT something, I have to give it the full context first: my goals, my current workout, my injuries, how my lifts have been going. Every question starts with a wall of background, and the answer is only as good as what I remembered to type.

So I asked: why not combine a workout tracking app with an AI agent that already knows all of that? JackZilla's coach reads your real data — your goals, workout history, personal records, and profile — so you can just ask a question and get an answer that fits *you*.

The second reason is **accessibility**. Many people starting out at the gym have no idea what to do, and a personal trainer is expensive. I wanted beginners to have something close to a real coach: it suggests a plan, explains why a lift has stalled, and answers injury and safety questions with research behind them, without the price tag.

A few principles shaped how it works:

- **Context should be automatic.** You shouldn't have to re-explain yourself every time you ask a question.
- **The coach should speak up first.** Instead of waiting to be asked, JackZilla notices when a lift has plateaued and starts the conversation.
- **You stay in control.** The coach proposes workout plans and resolves insights, but nothing is applied until you explicitly confirm.

---

## 🌟 Features

- 🔐 **Secure auth** — JWT-based login/registration with an onboarding flow to capture goals, skill level, and stats
- 🏋️ **Workout tracking** — build custom workouts or start from predefined templates, log sets/reps/weight per session, view workout history
- 🏆 **Personal records** — automatic PR detection per exercise, with stats (heaviest lift, most improved exercise, monthly PR count) and per-exercise history charts
- 🤖 **AI Coach chat** — a Google ADK / Gemini-powered agent with multiple chat sessions, live access to your data (profile, history, PRs, current active workout), and web search for research-backed answers. It delegates to three specialized sub-agents:
  - **Workout Plan Generator** — proposes a full workout plan on request, which you review and explicitly apply (never auto-applied)
  - **Injury Safety Specialist** — answers injury/safety-related training questions
  - **Progress Insight Agent** — powers stagnation detection (see below)
- 📉 **Stagnation detection** — a nightly job flags exercises where weight hasn't progressed over enough sessions/time, surfaced as a dismissible insight card on the home screen. Tapping "Ask Coach" starts a conversation about it; the agent only marks it resolved once you've engaged and explicitly agree — mirroring the plan-proposal confirm pattern, never unilaterally
- 📊 **Home dashboard** — total workouts, this week's count, current goal, a weekly training streak (3+ workout days in a week keeps it alive), and recent workouts/PRs at a glance
- 🎥 **Exercise library** with demo videos
- 🌐 **Runs on mobile and web** — one Expo codebase for Android, iOS, and the browser

### Planned (v2)
- **Consistency tracking** — flag when workout frequency drops off from a user's usual pattern
- **Muscle-group balance** — flag lopsided training (e.g. heavy chest/arms, neglected back/legs)

Both would reuse the same insight/detection architecture as stagnation detection, just with a different rule per insight type.

---

## 🧠 How the AI Coach Works

The coach is a Google ADK agent embedded directly in the Spring Boot backend. The root agent answers questions and delegates to sub-agents (used as tools) when a request fits their specialty.

- **Data tools** — the agent can look up workout history, personal records and stats, per-exercise PR history, previous performance, workout split, and the current active session.
- **Web search** — a Linkup-powered search tool lets it cite current research instead of guessing.
- **Safe by design** — the user ID is injected into the agent's session state server-side, never accepted as a model-supplied argument, so a crafted prompt can't make the coach read another user's data.
- **Propose → confirm → apply** — workout plans and insight resolutions are *proposed* by the agent and only take effect when you tap the confirm button.
- **Scheduled jobs** — stagnation detection runs nightly at 4 AM, and stale unfinished workout entries are cleaned up at 3 AM.

---

## 🧱 Tech Stack

**Backend** — Spring Boot 3.5 (Java 21), PostgreSQL, Spring Security + JWT, Google ADK Java (`com.google.adk`) with Gemini 3.6 Flash for the AI coach, Linkup for web search.

**App (primary frontend)** — React Native 0.86 + Expo SDK 57 with Expo Router, TypeScript, and NativeWind (Tailwind). Runs on Android, iOS, and web via React Native Web.

**Legacy web client** (`frontend-react/frontend`) — an earlier Vite/React client; no longer maintained now that the Expo app covers web too.

---

## 🚀 Getting Started

**Prerequisites:** Java 21, Node.js, and a PostgreSQL database.

Clone the repository, then set up each piece:

### Backend
```
cd backend_springboot/backend
```
Create `src/main/resources/application-secrets.properties` (gitignored) with your DB credentials, JWT secret, and API keys:
```properties
spring.datasource.url=jdbc:postgresql://<host>:<port>/<db>
spring.datasource.username=<user>
spring.datasource.password=<password>
app.jwtsecret=<your-jwt-secret>
GEMINI_API_KEY=<your-gemini-api-key>
LINKUP_API_KEY=<your-linkup-api-key>
```
Then run:
```
./mvnw spring-boot:run
```
The API serves on `http://localhost:8080`. Tables are created automatically on first run.

### App (Expo)
```
cd frontend-react/gym-ai-mobile
npm install
npx expo start
```
Press `a` for Android, `i` for iOS, or `w` for web — or run `npm run web` directly.

By default the app points at `http://localhost:8080` (or `10.0.2.2:8080` on the Android emulator). Override with an `EXPO_PUBLIC_API_URL` env var if your backend runs elsewhere.

> Running in the browser? Make sure your web origin is listed in `app.cors.allowed-origins` in `application.properties` (defaults include `localhost:4173`, `8081`, and `19006`).

### Tests
```
# Backend (uses an in-memory H2 database - never touches your real DB)
cd backend_springboot/backend
./mvnw test

# App logic (streak/date helpers, web alert behaviour) - Node's built-in runner, no extra packages
cd frontend-react/gym-ai-mobile
npm test
```
The backend suite covers login/registration, ownership checks (one user can't read or change another user's data), profile picture upload rules, CORS, the health endpoint, and the core log-a-workout flow.

### Deploying (web link / installable PWA)
The web build is installable ("Add to Home Screen") and the backend ships as a Docker image. See [DEPLOYMENT.md](DEPLOYMENT.md) for the step-by-step guide (Render + Supabase + any static host).

### Legacy web client (optional)
```
cd frontend-react/frontend
npm install
npm run dev
```
