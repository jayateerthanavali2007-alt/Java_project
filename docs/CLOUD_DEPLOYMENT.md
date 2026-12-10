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

## Step 1: Provision & Seed Cloud MySQL (Railway MySQL / Aiven)

1. Create a MySQL 8 database service (e.g., **MySQL** in a Railway project).
2. Note the generated connection details (`MYSQLHOST`, `MYSQLPORT`, `MYSQLUSER`, `MYSQLPASSWORD`, `MYSQLDATABASE`).
3. **Migrate your schema and existing local data** (choose Option A or B):

   - **Option A — Export local MySQL database and import into cloud MySQL:**
     ```powershell
     mysqldump -h localhost -u root -p bharatair_db > bharatair_backup.sql
     mysql -h <MYSQLHOST> -P <MYSQLPORT> -u <MYSQLUSER> -p <MYSQLDATABASE> < bharatair_backup.sql
     ```
     *(Delete `bharatair_backup.sql` after importing so you don't push a large dump file to GitHub.)*

   - **Option B — Initialize empty schema and import JSON datasets directly:**
     1. Run `database/bharatair_db.sql` and `database/price_alerts_tables.sql` against your cloud MySQL database.
     2. Temporarily point `MYSQL*` env vars in your terminal to the cloud database and run the CLI importer:
        ```powershell
        cd C:\Projects\Java_Project\backend-java
        java -jar target\bharatair-backend-2.0.0.jar --import
        ```

---

## Step 2: Deploy `backend-java/` (Railway / Docker Host)

`backend-java/` includes:
- `backend-java/Dockerfile` (multi-stage Maven + Eclipse Temurin Java 21 JRE build)
- `backend-java/.dockerignore` (excludes `target/` and local `.env*` secrets)
- `backend-java/railway.toml` (configures `DOCKERFILE` build and `/` health check)

### Railway Setup
1. Add a new service from your GitHub repo in the same Railway project as MySQL.
2. Set **Root Directory** to `backend-java`.
3. Set **Environment Variables**:
   - `MYSQLHOST`, `MYSQLPORT`, `MYSQLUSER`, `MYSQLPASSWORD`, `MYSQLDATABASE` *(on Railway, link directly from your MySQL service variables)*
   - `DB_USE_SSL=false` *(set to `true` only if your MySQL provider requires TLS)*
   - `CORS_ORIGINS=https://<your-frontend-domain>.vercel.app`
   - Optional: `ENABLE_BACKGROUND_ALERT_SCHEDULER=true`, `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD`, `SMTP_FROM`, `GROQ_API_KEY`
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
