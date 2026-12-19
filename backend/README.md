# VYLO FastAPI Backend (`v1.1.0`)

Lightweight, stateless Python FastAPI backend optimized for **Render's free hosting plan**.

## Endpoints
- `GET /health` or `GET /api/v1/health` — Live connection test & provider availability matrix
- `GET /api/v1/providers` — Detailed provider availability (Instagram tokenless/token mode, YouTube Data API v3 / oEmbed mode, Direct HTTPS status)
- `GET /api/v1/resolve?url=<HTTPS_URL>` — Resolves YouTube metadata/thumbnails, tokenless Instagram oEmbed (`v25.0`), or verified direct HTTPS media links
- `GET /api/v1/text/hashtags?text=<CAPTION>` — Unicode hashtag & mention extractor

## One-Click Render Free Deployment
1. Go to [https://dashboard.render.com/](https://dashboard.render.com/) and sign in with GitHub.
2. Click **New + → Blueprint** and connect your GitHub repository (`steven6565/vylo`).
3. Render automatically reads [`../render.yaml`](../render.yaml) (configured for `plan: free`, `rootDir: backend`, `healthCheckPath: /health`).
4. In **Environment Variables**, optionally add:
   - `YOUTUBE_API_KEY` — Your free Google Cloud **YouTube Data API v3** key (for full descriptions, durations, and tags; falls back to official oEmbed automatically if omitted).
   - `INSTAGRAM_ACCESS_TOKEN` — Optional; leave blank to use Meta's **tokenless `v25.0` Instagram oEmbed API**.
   - `AUTHORIZED_MEDIA_JSON` — Optional JSON map of user-owned content IDs to direct HTTPS CDN URLs.
5. Click **Apply**. Once live, copy your `https://your-service.onrender.com` URL and paste it into **VYLO App → Settings → API & Update Configuration → Authorized Backend HTTPS URL**, then tap **Test Backend Connection**.

> **Note:** Render free web services spin down after ~15 minutes of inactivity and wake automatically on the next request (~20–40s cold start).

## Local Development
```bash
cd backend
python3 -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt
cp .env.example .env
uvicorn main:app --reload --port 8000
```

Run tests:
```bash
python3 -m unittest test_backend.py -v
```
