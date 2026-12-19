# API Configuration Guide

VYLO contains **no hardcoded API keys, tokens, or secrets**. All credentials are optional and stored locally on-device via Jetpack DataStore (`Settings → API & Update Configuration`).

## 1. YouTube Data API v3 (Optional)
- Without a key, VYLO uses YouTube's public oEmbed endpoint (`https://www.youtube.com/oembed`) for video title, channel name, and available HD thumbnails.
- To unlock full video descriptions, ISO-8601 duration, and tags/hashtags:
  1. Create a project in Google Cloud Console and enable **YouTube Data API v3**.
  2. Create an API key (restrict it to YouTube Data API v3).
  3. Paste the key into **Settings → API & Update Configuration → YouTube Data API v3 Key**.

## 2. Meta / Instagram oEmbed Access Token (Optional)
- Without a token, VYLO recognizes and canonicalizes Instagram Reel, Post, TV, and Story links and displays a transparent authorization notice.
- To fetch public post metadata/covers through Meta's official API:
  1. Create a Meta Developer app with **oEmbed Read** permission approved.
  2. Generate an App Access Token (`APP_ID|CLIENT_TOKEN`) or short-lived token.
  3. Paste it into **Settings → API & Update Configuration → Meta oEmbed Access Token**.

## 3. Authorized Backend Resolver Contract (Optional)
If you operate your own authorized HTTPS backend serving media you own or have permission to distribute, configure its base URL in **Settings → API & Update Configuration → Authorized Backend HTTPS URL**.

VYLO sends:
```
GET {baseUrl}/api/v1/resolve?url={encodedTargetUrl}
Accept: application/json
```

Expected JSON response schema:
```json
{
  "platform": "YOUTUBE | INSTAGRAM | DIRECT_MEDIA",
  "kind": "VIDEO | REEL | SHORT | AUDIO | PHOTO | CAROUSEL",
  "id": "optional-id",
  "title": "Media Title",
  "creatorName": "Creator Name",
  "creatorHandle": "@handle",
  "caption": "Optional caption with #hashtags",
  "description": "Optional full description",
  "durationSeconds": 125,
  "thumbnailUrl": "https://...",
  "coverUrl": "https://...",
  "officialPlaybackUrl": "https://...",
  "notice": "Optional provider notice",
  "formats": [
    {
      "id": "mp4_1080",
      "label": "1080p Full HD",
      "extension": "mp4",
      "mimeType": "video/mp4",
      "category": "VIDEO",
      "url": "https://your-authorized-cdn.example/video-1080p.mp4",
      "width": 1920,
      "height": 1080,
      "fileSizeBytes": 15728640
    }
  ],
  "carouselItems": []
}
```

## 4. GitHub Releases Update Repo (Optional)
Set `owner/repo` (default configured via `GITHUB_UPDATE_REPO` in `app/build.gradle.kts` or editable in Settings). VYLO queries `https://api.github.com/repos/{owner}/{repo}/releases/latest` and shows an update prompt **only** when a newer stable semver tag is published.
