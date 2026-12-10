# BharatAir Index Frontend

React + Vite dashboard for domestic economy airfare analytics.

## Connect your JSON

Replace `src/data/bharatair12Days.json` with your own JSON data. Keep the filename and import path unchanged.

The parser supports:
1. SQL-style object with `routes`, `daily_fare_stats`, and optional `flight_highlights`.
2. A flat array of flight records, or `{ "flights": [...] }`, `{ "records": [...] }`, `{ "data": [...] }`.
3. A nested route object such as `{ "BLR-DEL": { "2026-12-07": { "mean": 5000 } } }`.

## Run locally

Copy `.env.example` to `.env` if you need a custom backend URL (defaults to `http://localhost:8000` for the Spring Boot backend).

Install Node.js LTS, then open a terminal in this folder:

```bash
npm install
npm run dev
```

Open the localhost URL Vite displays (normally http://localhost:5173).

## Build for Vercel

Push this folder to GitHub and import the repository in Vercel.

- Framework preset: Vite
- Build command: `npm run build`
- Output directory: `dist`

The included `vercel.json` configures SPA routing.
