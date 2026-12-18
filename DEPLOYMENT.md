# Deploying JackZilla as a web link (installable PWA)

The plan: one link you can send to anyone. On a phone they can open it in the browser, or "Add to Home Screen" and
it behaves like an app (own icon, full screen, no browser bars).

```
 phone / laptop browser
        │  https
        ▼
 Static website  ──────────►  Spring Boot API (Docker, Render)  ──►  Supabase Postgres
 (the Expo web export)              │
 Netlify / Vercel / Cloudflare      └──►  Gemini + Linkup APIs (Jack, the AI coach)
```

Everything the code needs for this is already in the repo. What is left is account/config work that only you can do
(accounts, secrets, clicking "deploy"). This guide walks through it in order.

**Time:** about 45 minutes the first time, most of it waiting for builds.
**Cost:** nothing, on the free tiers described below.

---

## What is already done in the code

| Area | What was added |
|---|---|
| Installable app | `public/manifest.json`, icons (192, 512, maskable, Apple touch icon), favicon, link-preview image. Generated from the JackZilla logo by `scripts/generate-pwa-assets.py`. |
| Page head | `src/app/+html.tsx` (manifest link, theme colour, iPhone "Add to Home Screen" tags, link-preview tags) and the page title in `src/app/_layout.tsx`. |
| Static hosting | The workout-history screen was a dynamic route (`/workout-history/123`), which static hosts can't serve. It is now `/workout-history?id=123`. |
| Backend container | `backend_springboot/backend/Dockerfile` + `.dockerignore` (secrets are never copied into the image), tuned for a 512 MB machine. |
| Hosting config | The backend reads `PORT`, CORS origins, database, JWT secret and API keys from environment variables. SQL logging is off by default. |
| Cold starts | `GET /api/health` (public, no database). The app calls it the moment it opens so a sleeping server starts waking up immediately. Login shows a friendly message if the server is still starting. |
| Profile pictures | Stored in a public Supabase Storage bucket instead of the server's disk, so they survive restarts and redeploys (Step 1b). If a stored picture is ever missing, the profile shows initials instead of a blank circle. |

There is deliberately **no service worker**. It would make the app work offline, but it also makes updates sticky
(people keep seeing an old version until the cache clears), and the app is useless offline anyway because everything
comes from the API. The manifest alone is what makes it installable.

---

## Step 0: Put the code on GitHub

Render deploys from a GitHub repo. Merge `audit-and-deployment` into `main` (or deploy that branch directly) and push.
Check that none of these are committed: `.env`, `application-secrets.properties` (both are in `.gitignore`).

## Step 1: Get the Supabase connection details

Supabase stays as the database. One catch: the "direct" host (`db.<project-ref>.supabase.co`) that works on your laptop
is **IPv6-only** on the free plan, and hosting providers often only have IPv4. Use the **Session pooler** instead; it
works over IPv4 for everyone.

1. Supabase dashboard → your project → **Connect** (top bar) → find **Session pooler**.
2. Note these three things:
   - **Host**, like `aws-0-<region>.pooler.supabase.com`
   - **Port**: `5432` (session mode)
   - **User**: `postgres.<project-ref>` (note the dot and project ref; plain `postgres` does not work on the pooler)
3. You also need the database **password** (Project Settings → Database; reset it there if you've lost it).

Your JDBC URL then looks like:

```
jdbc:postgresql://aws-0-<region>.pooler.supabase.com:5432/postgres?sslmode=require
```

> Use port 5432 (session mode), not 6543 (transaction mode). The app uses prepared statements, which transaction mode
> handles poorly.

## Step 1b: Create the picture bucket in Supabase Storage

Profile pictures can't live on Render's disk (it is wiped on every restart), so they go in a Supabase Storage
"bucket". The backend uploads to it, and the app then loads each picture straight from Supabase.

1. Supabase dashboard → **Storage** → **New bucket**.
2. Name it `profile-pictures`. (Any other name works too, but then set `SUPABASE_BUCKET` in Step 2.)
3. Turn **Public bucket** on. That only means "anyone holding a picture's exact link can view it", which is what the
   app needs to display it. Files get random names, so links can't be guessed, and outsiders can't list, upload or
   delete anything. If the dialog offers a file size limit and allowed file types, use 5 MB and
   `image/jpeg, image/png, image/webp`; the backend enforces the same rules either way.
4. **Create** it. Don't add any policies: the backend uses a secret key that bypasses them, and a broad "select"
   policy would let anyone list every file.
5. Collect two values for Step 2:
   - **Project URL**: `https://<project-ref>.supabase.co` (Project Settings → API, or the **Connect** dialog).
   - **Secret key**: Project Settings → **API Keys** → the `sb_secret_...` key (create one if there isn't one yet).
     If your dashboard only shows the older keys, the `service_role` key works the same way.

> The secret key can read, write and delete everything in your project. Treat it like a password: paste it only
> into Render's environment variables, never into the app, the web build, a chat message or Git.

## Step 2: Deploy the backend on Render

1. [render.com](https://render.com) → **New +** → **Web Service** → connect your GitHub repo.
2. Settings:
   | Field | Value |
   |---|---|
   | Root Directory | `backend_springboot/backend` |
   | Language / Runtime | **Docker** (it finds the `Dockerfile` itself) |
   | Branch | `main` (or `audit-and-deployment`) |
   | Instance Type | **Free** |
   | Health Check Path | `/api/health` |
3. **Environment variables** (Advanced → Add environment variable):

   | Name | Value |
   |---|---|
   | `SPRING_DATASOURCE_URL` | the JDBC URL from Step 1 |
   | `SPRING_DATASOURCE_USERNAME` | `postgres.<project-ref>` |
   | `SPRING_DATASOURCE_PASSWORD` | your database password |
   | `APP_JWTSECRET` | a **new** random secret, at least 64 characters. Generate one with `openssl rand -base64 64` and paste it in. Don't reuse your local one. |
   | `GEMINI_API_KEY` | your Gemini key |
   | `LINKUP_API_KEY` | your Linkup key |
   | `SUPABASE_URL` | the Project URL from Step 1b, like `https://<project-ref>.supabase.co` |
   | `SUPABASE_SECRET_KEY` | the secret key from Step 1b |
   | `SUPABASE_BUCKET` | only if your bucket isn't called `profile-pictures` |
   | `APP_CORS_ALLOWED_ORIGINS` | your website's address once you know it (Step 4). Put `http://localhost:4173` for now. |

   Do **not** set `PORT`; Render provides it and the app already follows it.

   If you leave `SUPABASE_URL` out, pictures are saved on the server's disk instead (fine on your laptop; on Render
   they vanish on restart). If you set the URL but not the key, the backend refuses to start and says why.
4. **Create Web Service.** The first build takes several minutes (it compiles the Java project inside Docker).
5. When it says "Live", open `https://<your-service>.onrender.com/api/health`. You should see `{"status":"UP"}`.
   Copy that base URL; you need it in Step 3.

The first start creates/updates the tables in Supabase automatically (`ddl-auto=update`), exactly as it does on your
laptop, against the same database.

## Step 3: Build the web app

On your machine:

```bash
cd frontend-react/gym-ai-mobile
npm ci
EXPO_PUBLIC_API_URL=https://<your-service>.onrender.com npx expo export -p web
```

(Use the Render URL from Step 2, with `https://` and no trailing slash.) The result is a folder called `dist/`, which
is the whole website. `EXPO_PUBLIC_API_URL` is baked in at build time, so if the backend address ever changes you
need to rebuild.

Quick local check before uploading (optional): `npx serve dist` and open the address it prints.

## Step 4: Put the website online

Any static host works. The simplest for a first try is **Netlify Drop** (no git, no CLI):

1. Go to [app.netlify.com/drop](https://app.netlify.com/drop) (free account).
2. Drag the `dist` folder onto the page. You get an address like `https://something-random.netlify.app`.
3. Optional: Site configuration → change site name to something nice like `jackzilla`.

Alternatives with the same result: Cloudflare Pages, Vercel, or Expo's own `eas deploy`. For all of them the thing to
publish is the `dist` folder, with no build command on their side (you already built it).

## Step 5: Allow the website to talk to the backend (CORS)

Browsers block a website from calling an API unless the API says that website is allowed.

1. Render → your service → **Environment** → change `APP_CORS_ALLOWED_ORIGINS` to your website's exact address, for
   example `https://jackzilla.netlify.app` (no trailing slash, `https`, exact spelling).
2. Save. Render restarts the service (about a minute).

If you have several addresses, separate them with commas.

## Step 6: Try it

1. Open your site. The first load may take up to a minute if the backend was asleep (see below).
2. Register, finish onboarding, log a workout, chat with Jack.
3. **Android (Chrome):** menu (⋮) → **Install app** / **Add to Home screen**.
   **iPhone (Safari):** Share button → **Add to Home Screen**. (It has to be Safari on iPhone.)
4. Open it from the home-screen icon: it should be full screen with the JackZilla icon.
5. **Picture persistence check:** Profile → tap the picture circle → choose a photo → **Upload Photo**. Then restart
   the service in Render and reload the app: the picture should still be there. Upload a second one and look in the
   bucket in the Supabase dashboard: it should hold only the newest picture (the old one is deleted on replace).

## Step 7 (optional): Nicer link previews on LinkedIn / Slack / iMessage

Link previews need an absolute image address, which you only know after Step 4. So rebuild once with it:

```bash
EXPO_PUBLIC_API_URL=https://<your-service>.onrender.com \
EXPO_PUBLIC_SITE_URL=https://<your-site>.netlify.app \
npx expo export -p web
```

and drag the new `dist` onto the same Netlify site again. LinkedIn caches previews; to refresh one use the
[Post Inspector](https://www.linkedin.com/post-inspector/).

## Step 8 (later, together): Demo account

Register a throwaway account through the live site (e.g. `demo@...`), finish onboarding, and log a couple of
workouts so the dashboard isn't empty when the person first opens it. Put the login in the message you send.

---

## What to expect (known limitations)

- **Cold starts.** Render's free tier puts the backend to sleep after 15 minutes without traffic. The next visit
  takes roughly a minute to wake it (possibly a few minutes; see the measurements at the bottom). The app pings `/api/health` as soon as it opens, so the wake-up runs while the
  person looks at the login screen. If they try to log in before it's up they see "Can't reach the server... try
  again shortly" rather than a crash.
  *Optional:* to avoid it entirely for a day or two (e.g. while the person is looking at it), a free uptime monitor
  such as UptimeRobot pinging `https://<service>.onrender.com/api/health` every 5 minutes keeps it awake. The free
  tier's 750 hours/month covers one always-on service.
- **Profile pictures** are kept in your Supabase bucket, so they survive restarts. Anyone holding a picture's exact
  link can view it (that is what a public bucket means; the names are random). Replacing a picture deletes the old
  one. Pictures uploaded before this change were on the server's disk and are gone; those users just see their
  initials until they upload again. The free plan includes 1 GB of storage, plenty for profile pictures.
- **Supabase pauses idle free projects.** Per Supabase's docs, free projects with low activity may be paused after
  about a week. A paused project has no database, so the app shows errors until you press **Restore** in the
  Supabase dashboard. If the link will sit unused for a while, open it once before you send it to someone.
- **Gemini limits.** There is no rate limiting. That is fine for one or two people. If the link gets shared widely,
  add it first.
- **Logins last 30 days** (`app.jwtExpirationMs`). Changing `APP_JWTSECRET` logs everyone out.
- **Updating.** Backend: push to GitHub and Render redeploys. Frontend: rebuild (`expo export`) and re-drop `dist`.
  People who installed it to their home screen get the new version the next time they open it (no service worker, so
  no stale cache).

## Troubleshooting

| Symptom | Likely cause |
|---|---|
| Browser console: `blocked by CORS policy` | `APP_CORS_ALLOWED_ORIGINS` doesn't exactly match the site address (check `https`, spelling, no trailing slash). |
| Login says "Can't reach the server" and never recovers | Wrong `EXPO_PUBLIC_API_URL` at build time (must be the Render address with `https://`); rebuild and re-upload. |
| Render logs: `Connection ... refused` / `Network is unreachable` to the database | You used the direct Supabase host. Use the **Session pooler** host (Step 1). |
| Render logs: `password authentication failed` | Username must be `postgres.<project-ref>` on the pooler, and the password must be the database password. |
| Render logs: `OutOfMemoryError` or the service restarts repeatedly | The free instance has 512 MB. Check that nothing else was added to the image; see the measurements below. |
| Uploading a profile picture says "Could not save the picture right now" | Render can't use the bucket. Check `SUPABASE_URL` (just `https://<ref>.supabase.co`), `SUPABASE_SECRET_KEY`, and that a bucket with exactly the name in `SUPABASE_BUCKET` exists. Render's logs say which: look for "Supabase Storage rejected...". |
| A picture uploads fine but the profile shows initials | The bucket isn't **public**. Edit the bucket in Supabase and turn Public bucket on. |
| Render won't start: "SUPABASE_URL is set but SUPABASE_SECRET_KEY is missing" | Add the key, or remove the URL. |
| Chat with Jack fails | `GEMINI_API_KEY` / `LINKUP_API_KEY` missing or wrong in Render's environment. |
| Page works at `/` but a deep link 404s | The host needs to serve `workout.html` at `/workout` ("pretty URLs"); Netlify, Vercel and Cloudflare Pages do this by default. |

## Tested locally

Everything below was run on a development machine, not on Render, Supabase or Netlify themselves.

**Backend image**, built and run with Render's free-tier limits (512 MB RAM, 0.1 CPU) against a throwaway Postgres:

- Register, login, wrong password (401), protected endpoints without a token (403), `/api/health`.
- CORS: the configured origin is allowed (including PATCH), any other origin is rejected.
- Profile-picture upload lands in the folder set by `APP_UPLOAD_DIR` and is served back.
- Runs as a non-root user. Memory sits around 245-260 MB of the 512 MB, and nothing was killed for running out of memory.
- Environment variables for the port, database, JWT secret and CORS all took effect.
- Picture storage: with `SUPABASE_URL`, `SUPABASE_SECRET_KEY` and `SUPABASE_BUCKET` set, the packaged image uploaded
  to a **fake** Supabase server (correct URL, headers and image bytes), returned and saved the public URL, wrote
  nothing to disk, and deleted the old picture only after the new one was saved. It was **not** tried against real
  Supabase (no credentials were used), so your first upload in Step 6 is the real proof. The one request I couldn't
  confirm from Supabase's docs is the delete call; that is why Step 6 asks you to check the bucket holds only one file.

**Web build**, served from a static server with "pretty URLs" (like Netlify) and pointed at that container:

- One page title, the manifest link, theme colour, Apple home-screen tags and absolute link-preview image URLs in the head.
- Every icon in the manifest is served with the size it declares; favicon, Apple icon and preview image all load.
- Login from the static site to the backend across origins, the home dashboard, and the workout-history screen at `/workout-history?id=…` (a direct request to that URL also works).
- With the backend stopped, login shows the "Can't reach the server…" message. With a profile-picture file missing on the server, the profile shows initials.

**Cold-start time** of the backend image, measured with Docker CPU limits (time until `/api/health` answers):

| CPU available | Start-up |
|---|---|
| 1 CPU | about 8 seconds |
| 0.5 CPU | about 27 seconds |
| 0.1 CPU (Render free tier's stated limit) | about 175 seconds |

Start-up is pure CPU work (loading Spring, Hibernate and the Gemini agent library), so it scales with how much CPU the
host gives it. Turning off Hibernate's schema check made almost no difference. I can't tell how strictly Render
enforces 0.1 CPU in practice (it may allow short bursts), so treat roughly 1 minute as the hopeful case and about
3 minutes as the worst case. The first wake-up after a deploy is the one to watch. If it is much slower than you want,
the options are the keep-warm monitor above, or Render's cheapest paid instance (more CPU, never sleeps; check their
pricing page).

**Not tested:** the real Render / Supabase pooler / Netlify path, installing on a real phone, or iPhone Safari. Step 6
is where you find out.
