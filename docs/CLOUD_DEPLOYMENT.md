# BharatAir Index — Cloud Deployment Guide

Deploy BharatAir Index for a permanent 24/7 shareable link using **Vercel** (frontend) + **Railway** or any Docker host (Java backend + MySQL), while keeping `localhost` working unchanged.

## Localhost Compatibility

Deploying to the cloud **does not break `localhost`**:
- **Frontend (`frontend/src/services/api.js`)**: Uses `VITE_API_URL` from Vercel when deployed, and falls back to `http://localhost:8000` locally.
- **Backend (`backend-java/`)**: Uses OS environment variables in the cloud (higher priority) and reads your gitignored local `backend-java/.env` locally via `DotenvEnvironmentPostProcessor`.
- **CORS (`CorsConfig.java`)**: Simultaneously permits `http://localhost:*`, `http://127.0.0.1:*`, `https://*.vercel.app`, and any origins listed in `CORS_ORIGINS`.

---

## Pre-Flight Security Check (Before Pushing to GitHub)

1. Verify `.env` files are never tracked by Git (`backend-java/.env` and any root `.env.txt` are excluded by `.gitignore`).
2. Never commit database passwords, `SMTP_PASSWORD`, or `GROQ_API_KEY`.
3. Initialize and push to GitHub from `C:\Projects\Java_Project`:
   ```powershell
   git init
   git status   # Confirm no .env or .env.txt files appear
   git add .
   git commit -m "Prepare BharatAir Index for cloud deployment"
   ```

---

## Step 1: Choose Cloud Database Mode (Pure Java H2 vs. Railway MySQL)

- **Option A — 100% Pure Java Embedded H2 (Default, No External DB Service Needed):**
  - `backend-java` defaults to embedded H2 everywhere and bundles the seed JSON datasets inside `src/main/resources/datasets/`.
  - No Railway MySQL service is required; all `369` routes and `4,305` daily fare records auto-seed into `/app/data/bharatair_db` on startup.
  - *(Optional)* Attach a Railway Volume mounted at `/app/data` if you want newly created Price Alerts to persist across container redeploys.

- **Option B — Managed Railway MySQL (Optional):**
  - If you prefer an external MySQL database, provision Railway MySQL, import `bharatair_db` via `mysqldump`, link `MYSQLHOST`, `MYSQLPORT`, `MYSQLUSER`, `MYSQLPASSWORD`, `MYSQLDATABASE` to the backend service, and set `DB_MODE=mysql`.

---

## Step 2: Deploy `backend-java/` (Railway / Docker Host)

`backend-java/` includes:
- `backend-java/Dockerfile` (multi-stage Maven + Eclipse Temurin Java 21 JRE build with `/app/data` writable by `appuser`)
- `backend-java/.dockerignore` (excludes `target/`, local `data/`, and `.env*` secrets)
- `backend-java/railway.toml` (configures `DOCKERFILE` build and `/` health check)

### Railway Setup
1. Add a new service from your GitHub repo on Railway.
2. Set **Root Directory** to `backend-java`.
3. Set **Environment Variables**:
   - **If using pure Java H2 (default):** no database variables are required (optionally set `CORS_ORIGINS=https://<your-frontend-domain>.vercel.app`, `GROQ_API_KEY`, `SMTP_*`).
   - **If using Railway MySQL:** set `DB_MODE=mysql` and link `MYSQLHOST`, `MYSQLPORT`, `MYSQLUSER`, `MYSQLPASSWORD`, `MYSQLDATABASE` from your MySQL service (`DB_USE_SSL=false`).
4. Generate a public domain in Railway Networking (for example, `https://bharatair-api.up.railway.app`).
5. Verify health & API docs:
   - `https://<your-backend-domain>/` → `{"message":"BharatAir Index Backend is running!"}`
   - `https://<your-backend-domain>/api/routes` → JSON route list
   - `https://<your-backend-domain>/swagger-ui.html` → Swagger UI

*(If deploying to another Docker host such as Render or Fly.io, point the service at `backend-java/Dockerfile`, set `PORT` if required, and supply the same MySQL and `CORS_ORIGINS` variables.)*

---

## Step 3: Deploy `frontend/` (Vercel)

`frontend/vercel.json` is already configured for React SPA routing.

1. Import your GitHub repository in **Vercel**.
2. Configure Project Settings:
   - **Root Directory:** `frontend`
   - **Framework Preset:** `Vite`
   - **Build Command:** `npm run build`
   - **Output Directory:** `dist`
3. Add **Environment Variable**:
   - `VITE_API_URL` = `https://<your-backend-domain>` *(no trailing slash)*
4. Click **Deploy**.
5. Share the resulting `https://<your-app>.vercel.app` URL. If you attach a custom domain later, add it to `CORS_ORIGINS` on your backend service and redeploy/restart the backend.
