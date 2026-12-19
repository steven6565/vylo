"""
VYLO Smart Media Backend v1.2.0
Lightweight, stateless FastAPI backend designed for Render's free hosting plan.

Features:
- Current tokenless Meta Graph v25.0 Instagram oEmbed API (+ optional token override)
- YouTube Data API v3 metadata (secure server-side YOUTUBE_API_KEY env var) + oEmbed fallback
- Probed available YouTube thumbnails (maxres -> default)
- SSRF-protected direct authorized HTTPS media probing & format validation
- Bounded in-memory TTL response cache (zero Redis needed, Render free-tier friendly)
- Per-IP sliding-window rate limiter
- Automatic transient retry with exponential backoff
- Remote non-secret capability config (/api/v1/config)
- Provider health monitoring (/health, /api/v1/health, /api/v1/providers)
"""

from __future__ import annotations

import asyncio
import ipaddress
import json
import os
import re
import socket
import time
from collections import OrderedDict, deque
from typing import Any, Optional
from urllib.parse import parse_qs, urlparse

import httpx
from fastapi import FastAPI, Query, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

APP_VERSION = "1.2.0"
STARTED_AT = time.time()

YOUTUBE_API_KEY = os.getenv("YOUTUBE_API_KEY", "").strip()
INSTAGRAM_ACCESS_TOKEN = os.getenv("INSTAGRAM_ACCESS_TOKEN", "").strip()
META_GRAPH_VERSION = os.getenv("META_GRAPH_VERSION", "v25.0").strip() or "v25.0"
REQUEST_TIMEOUT = float(os.getenv("REQUEST_TIMEOUT_SECONDS", "12") or "12")
CACHE_TTL_SECONDS = int(os.getenv("CACHE_TTL_SECONDS", "300") or "300")
CACHE_MAX_ENTRIES = int(os.getenv("CACHE_MAX_ENTRIES", "128") or "128")
RATE_LIMIT_PER_MINUTE = int(os.getenv("RATE_LIMIT_PER_MINUTE", "60") or "60")
MAX_RETRIES = int(os.getenv("MAX_RETRIES", "2") or "2")
ALLOWED_ORIGINS = [
    o.strip() for o in os.getenv("ALLOWED_ORIGINS", "*").split(",") if o.strip()
]

try:
    AUTHORIZED_MEDIA_REGISTRY: dict[str, dict[str, Any]] = json.loads(
        os.getenv("AUTHORIZED_MEDIA_JSON", "{}") or "{}"
    )
    if not isinstance(AUTHORIZED_MEDIA_REGISTRY, dict):
        AUTHORIZED_MEDIA_REGISTRY = {}
except json.JSONDecodeError:
    AUTHORIZED_MEDIA_REGISTRY = {}

YOUTUBE_HOSTS = {
    "youtube.com",
    "www.youtube.com",
    "m.youtube.com",
    "music.youtube.com",
    "youtube-nocookie.com",
    "www.youtube-nocookie.com",
    "youtu.be",
}
INSTAGRAM_HOSTS = {
    "instagram.com",
    "www.instagram.com",
    "m.instagram.com",
    "instagr.am",
}
YOUTUBE_ID_RE = re.compile(r"^[A-Za-z0-9_-]{11}$")
INSTAGRAM_CODE_RE = re.compile(r"^[A-Za-z0-9_-]{5,40}$")
ISO_DURATION_RE = re.compile(r"^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$", re.IGNORECASE)
HASHTAG_RE = re.compile(r"#(\w+)", re.UNICODE)
MENTION_RE = re.compile(r"@([A-Za-z0-9._]{1,30})")
DISP_FILENAME_RE = re.compile(r'filename\*?=(?:UTF-8\'\')?"?([^";]+)"?', re.IGNORECASE)

EXT_MIME_MAP = {
    "mp4": "video/mp4",
    "m4v": "video/mp4",
    "webm": "video/webm",
    "mov": "video/quicktime",
    "mkv": "video/x-matroska",
    "3gp": "video/3gpp",
    "mp3": "audio/mpeg",
    "m4a": "audio/mp4",
    "aac": "audio/aac",
    "wav": "audio/wav",
    "flac": "audio/flac",
    "ogg": "audio/ogg",
    "opus": "audio/opus",
    "jpg": "image/jpeg",
    "jpeg": "image/jpeg",
    "png": "image/png",
    "webp": "image/webp",
    "gif": "image/gif",
}
MIME_EXT_MAP = {v: k for k, v in EXT_MIME_MAP.items()}
ALLOWED_CATEGORIES = {"VIDEO", "AUDIO", "COVER", "THUMBNAIL", "PHOTO"}


class TTLCache:
    """Lightweight bounded LRU + TTL cache suitable for Render's 512 MB free tier."""

    def __init__(self, max_entries: int = 128, ttl_seconds: int = 300) -> None:
        self.max_entries = max(1, max_entries)
        self.ttl_seconds = max(1, ttl_seconds)
        self._store: OrderedDict[str, tuple[float, Any]] = OrderedDict()

    def get(self, key: str) -> Any | None:
        entry = self._store.get(key)
        if entry is None:
            return None
        expires_at, value = entry
        if time.time() >= expires_at:
            self._store.pop(key, None)
            return None
        self._store.move_to_end(key)
        return value

    def set(self, key: str, value: Any) -> None:
        if key in self._store:
            self._store.move_to_end(key)
        self._store[key] = (time.time() + self.ttl_seconds, value)
        while len(self._store) > self.max_entries:
            self._store.popitem(last=False)

    def size(self) -> int:
        now = time.time()
        expired = [k for k, (exp, _) in self._store.items() if now >= exp]
        for k in expired:
            self._store.pop(k, None)
        return len(self._store)


class SlidingRateLimiter:
    """Simple per-IP sliding-window rate limiter."""

    def __init__(self, limit_per_minute: int = 60) -> None:
        self.limit = max(1, limit_per_minute)
        self._buckets: dict[str, deque[float]] = {}

    def allow(self, client_key: str, now: Optional[float] = None) -> bool:
        ts = time.time() if now is None else now
        cutoff = ts - 60.0
        bucket = self._buckets.setdefault(client_key, deque())
        while bucket and bucket[0] <= cutoff:
            bucket.popleft()
        if len(bucket) >= self.limit:
            return False
        bucket.append(ts)
        return True


response_cache = TTLCache(max_entries=CACHE_MAX_ENTRIES, ttl_seconds=CACHE_TTL_SECONDS)
rate_limiter = SlidingRateLimiter(limit_per_minute=RATE_LIMIT_PER_MINUTE)


class FormatOption(BaseModel):
    id: str
    label: str
    extension: str
    mimeType: str
    category: str
    url: str
    width: Optional[int] = None
    height: Optional[int] = None
    bitrateKbps: Optional[int] = None
    fileSizeBytes: Optional[int] = None


class ResolveResponse(BaseModel):
    platform: str
    kind: str
    id: Optional[str] = None
    title: str
    creatorName: Optional[str] = None
    creatorHandle: Optional[str] = None
    caption: Optional[str] = None
    description: Optional[str] = None
    hashtags: list[str] = Field(default_factory=list)
    durationSeconds: Optional[int] = None
    thumbnailUrl: Optional[str] = None
    coverUrl: Optional[str] = None
    officialPlaybackUrl: Optional[str] = None
    formats: list[FormatOption] = Field(default_factory=list)
    carouselItems: list[dict[str, Any]] = Field(default_factory=list)
    notice: Optional[str] = None
    providerMode: Optional[str] = None
    cached: bool = False
    backendVersion: str = APP_VERSION


app = FastAPI(
    title="VYLO Smart Media Backend",
    version=APP_VERSION,
    description=(
        "Policy-compliant FastAPI backend for VYLO Android Media Downloader v1.2.0 "
        "with caching, rate limiting, retries, SSRF protection, tokenless Instagram "
        "oEmbed v25.0, and YouTube Data API v3 metadata."
    ),
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=ALLOWED_ORIGINS or ["*"],
    allow_credentials=False,
    allow_methods=["GET", "OPTIONS"],
    allow_headers=["*"],
)


def extract_hashtags(text: Optional[str]) -> list[str]:
    if not text:
        return []
    seen: dict[str, None] = {}
    for match in HASHTAG_RE.finditer(text):
        seen[f"#{match.group(1)}"] = None
    return list(seen.keys())


def extract_mentions(text: Optional[str]) -> list[str]:
    if not text:
        return []
    seen: dict[str, None] = {}
    for match in MENTION_RE.finditer(text):
        seen[f"@{match.group(1)}"] = None
    return list(seen.keys())


def parse_iso_duration(iso: Optional[str]) -> Optional[int]:
    if not iso:
        return None
    m = ISO_DURATION_RE.match(iso.strip())
    if not m:
        return None
    hours = int(m.group(1) or 0)
    minutes = int(m.group(2) or 0)
    seconds = int(m.group(3) or 0)
    return hours * 3600 + minutes * 60 + seconds


def extract_extension(path: str) -> Optional[str]:
    last = path.rsplit("/", 1)[-1]
    if "." not in last:
        return None
    ext = last.rsplit(".", 1)[-1].lower()
    if 2 <= len(ext) <= 5 and ext.isalnum():
        return ext
    return None


def validate_format_option(fmt: FormatOption) -> bool:
    if not fmt.url.startswith("https://"):
        return False
    if fmt.category.upper() not in ALLOWED_CATEGORIES:
        return False
    if fmt.extension.lower() not in EXT_MIME_MAP:
        return False
    return True


def is_safe_public_https_url(url: str) -> bool:
    """Strict HTTPS + SSRF guard rejecting private, loopback, and link-local hosts."""
    try:
        parsed = urlparse(url)
    except Exception:
        return False
    if parsed.scheme.lower() != "https":
        return False
    host = (parsed.hostname or "").lower()
    if not host or "." not in host:
        return False
    if host in {"localhost", "127.0.0.1", "0.0.0.0", "::1"} or host.endswith(".local"):
        return False
    try:
        ip = ipaddress.ip_address(host)
        if ip.is_private or ip.is_loopback or ip.is_link_local or ip.is_reserved or ip.is_multicast:
            return False
    except ValueError:
        try:
            infos = socket.getaddrinfo(host, 443, proto=socket.IPPROTO_TCP)
            for info in infos:
                addr = info[4][0]
                ip = ipaddress.ip_address(addr)
                if ip.is_private or ip.is_loopback or ip.is_link_local or ip.is_reserved:
                    return False
        except Exception:
            return True
    return True


def parse_youtube(url: str) -> tuple[Optional[str], str]:
    parsed = urlparse(url)
    host = (parsed.hostname or "").lower()
    segments = [s for s in parsed.path.split("/") if s]
    qs = parse_qs(parsed.query)
    if host == "youtu.be":
        vid = segments[0] if segments else None
        return (vid if vid and YOUTUBE_ID_RE.match(vid) else None), "VIDEO"
    first = segments[0].lower() if segments else ""
    if first == "watch":
        vid = (qs.get("v") or [None])[0]
        return (vid if vid and YOUTUBE_ID_RE.match(vid) else None), "VIDEO"
    if first == "shorts":
        vid = segments[1] if len(segments) > 1 else None
        return (vid if vid and YOUTUBE_ID_RE.match(vid) else None), "SHORT"
    if first in {"embed", "v", "live"}:
        vid = segments[1] if len(segments) > 1 else None
        return (vid if vid and YOUTUBE_ID_RE.match(vid) else None), "VIDEO"
    vid = (qs.get("v") or [None])[0]
    return (vid if vid and YOUTUBE_ID_RE.match(vid) else None), "VIDEO"


def parse_instagram(url: str) -> tuple[Optional[str], str]:
    parsed = urlparse(url)
    segments = [s for s in parsed.path.split("/") if s]
    if not segments:
        return None, "PHOTO"
    first = segments[0].lower()
    if first in {"reel", "reels"}:
        code = segments[1] if len(segments) > 1 else None
        return (code if code and INSTAGRAM_CODE_RE.match(code) else None), "REEL"
    if first == "p":
        code = segments[1] if len(segments) > 1 else None
        return (code if code and INSTAGRAM_CODE_RE.match(code) else None), "PHOTO"
    if first == "tv":
        code = segments[1] if len(segments) > 1 else None
        return (code if code and INSTAGRAM_CODE_RE.match(code) else None), "VIDEO"
    if first == "stories":
        code = segments[2] if len(segments) > 2 else None
        return (code if code and INSTAGRAM_CODE_RE.match(code) else None), "VIDEO"
    if first == "share":
        sub = segments[1].lower() if len(segments) > 1 else ""
        code = segments[2] if len(segments) > 2 else None
        kind = "REEL" if sub in {"reel", "reels"} else "PHOTO"
        return (code if code and INSTAGRAM_CODE_RE.match(code) else None), kind
    if len(segments) >= 3 and segments[1].lower() in {"reel", "reels", "p", "tv"}:
        sub = segments[1].lower()
        code = segments[2]
        kind = "REEL" if sub in {"reel", "reels"} else ("VIDEO" if sub == "tv" else "PHOTO")
        return (code if INSTAGRAM_CODE_RE.match(code) else None), kind
    return None, "PHOTO"


def registry_formats_for(key: str) -> list[FormatOption]:
    entry = AUTHORIZED_MEDIA_REGISTRY.get(key)
    if not entry:
        return []
    out: list[FormatOption] = []
    for fmt_id, url in entry.items():
        if not isinstance(url, str) or not url.startswith("https://"):
            continue
        ext = extract_extension(urlparse(url).path) or "mp4"
        mime = EXT_MIME_MAP.get(ext, "application/octet-stream")
        cat = "AUDIO" if mime.startswith("audio/") else ("PHOTO" if mime.startswith("image/") else "VIDEO")
        opt = FormatOption(
            id=fmt_id,
            label=fmt_id.replace("_", " ").upper(),
            extension=ext,
            mimeType=mime,
            category=cat,
            url=url,
        )
        if validate_format_option(opt):
            out.append(opt)
    return out


async def fetch_with_retry(
    client: httpx.AsyncClient,
    method: str,
    url: str,
    params: Optional[dict[str, str]] = None,
    headers: Optional[dict[str, str]] = None,
    retries: int = MAX_RETRIES,
) -> httpx.Response:
    """Automatic retry with short exponential backoff on transient upstream failures."""
    last_exc: Optional[Exception] = None
    for attempt in range(retries + 1):
        try:
            resp = await client.request(method, url, params=params, headers=headers, follow_redirects=True)
            if resp.status_code in (429, 502, 503, 504) and attempt < retries:
                await asyncio.sleep(0.35 * (2 ** attempt))
                continue
            return resp
        except httpx.HTTPError as exc:
            last_exc = exc
            if attempt < retries:
                await asyncio.sleep(0.35 * (2 ** attempt))
                continue
    raise last_exc or httpx.HTTPError("Request failed")


async def probe_url_head(client: httpx.AsyncClient, url: str) -> tuple[bool, Optional[int], Optional[str], Optional[str]]:
    try:
        resp = await fetch_with_retry(client, "HEAD", url, retries=1)
        if resp.status_code >= 400:
            return False, None, None, None
        raw_len = resp.headers.get("content-length")
        size = int(raw_len) if raw_len and raw_len.isdigit() and int(raw_len) > 0 else None
        mime = (resp.headers.get("content-type") or "").split(";", 1)[0].strip().lower() or None
        disp = resp.headers.get("content-disposition")
        return True, size, mime, disp
    except httpx.HTTPError:
        return False, None, None, None


def error_response(status_code: int, code: str, message: str, provider: str = "system") -> JSONResponse:
    return JSONResponse(
        status_code=status_code,
        content={
            "error": {
                "code": code,
                "message": message,
                "provider": provider,
                "backendVersion": APP_VERSION,
            }
        },
    )


async def resolve_instagram(client: httpx.AsyncClient, url: str) -> ResolveResponse | JSONResponse:
    code, kind = parse_instagram(url)
    if not code:
        return error_response(400, "INVALID_INSTAGRAM_URL", "Could not detect a valid Instagram post or Reel ID.", "instagram")

    canonical = (
        f"https://www.instagram.com/reel/{code}/"
        if kind == "REEL"
        else (f"https://www.instagram.com/tv/{code}/" if kind == "VIDEO" else f"https://www.instagram.com/p/{code}/")
    )

    endpoint = f"https://graph.facebook.com/{META_GRAPH_VERSION}/instagram_oembed"
    params: dict[str, str] = {"url": canonical}
    mode = "tokenless_oembed"
    if INSTAGRAM_ACCESS_TOKEN:
        params["access_token"] = INSTAGRAM_ACCESS_TOKEN
        mode = "token_oembed"

    try:
        resp = await fetch_with_retry(client, "GET", endpoint, params=params, headers={"Accept": "application/json"})
    except httpx.TimeoutException:
        return error_response(504, "UPSTREAM_TIMEOUT", "Instagram oEmbed timed out. Please retry.", "instagram")
    except httpx.HTTPError as exc:
        return error_response(502, "UPSTREAM_ERROR", f"Unable to reach Meta oEmbed API: {exc}", "instagram")

    if resp.status_code == 200:
        data = resp.json()
        caption = data.get("title") or None
        author = data.get("author_name") or None
        thumb = data.get("thumbnail_url") or None
        tw = data.get("thumbnail_width")
        th = data.get("thumbnail_height")

        formats: list[FormatOption] = []
        if thumb and thumb.startswith("https://"):
            _, size, _, _ = await probe_url_head(client, thumb)
            formats.append(
                FormatOption(
                    id="ig_cover",
                    label="Reel Cover" if kind == "REEL" else "Original Cover",
                    extension="jpg",
                    mimeType="image/jpeg",
                    category="COVER" if kind == "REEL" else "THUMBNAIL",
                    url=thumb,
                    width=tw,
                    height=th,
                    fileSizeBytes=size,
                )
            )
        formats.extend(registry_formats_for(f"ig:{code}"))

        first_line = caption.splitlines()[0].strip()[:80] if caption else ""
        return ResolveResponse(
            platform="INSTAGRAM",
            kind=kind,
            id=code,
            title=first_line or f"Instagram {kind.title()} ({code})",
            creatorName=author,
            creatorHandle=f"@{author.lstrip('@')}" if author else None,
            caption=caption,
            description=caption,
            hashtags=extract_hashtags(caption),
            thumbnailUrl=thumb,
            coverUrl=thumb,
            officialPlaybackUrl=canonical,
            formats=[f for f in formats if validate_format_option(f)],
            notice=(
                f"Public info via Meta {META_GRAPH_VERSION} "
                f"{'tokenless' if mode == 'tokenless_oembed' else 'official'} oEmbed."
            ),
            providerMode=mode,
        )

    err_body: dict[str, Any] = {}
    try:
        err_body = resp.json().get("error", {})
    except Exception:
        pass
    err_code = err_body.get("code")
    err_msg = err_body.get("error_user_msg") or err_body.get("message") or f"Meta API returned HTTP {resp.status_code}."

    if err_code == 24 or resp.status_code == 404:
        return error_response(404, "MEDIA_NOT_FOUND", err_msg, "instagram")
    if resp.status_code in (401, 403):
        return error_response(403, "AUTH_REQUIRED", err_msg, "instagram")
    if resp.status_code == 429:
        return error_response(429, "RATE_LIMITED", "Meta API rate limit reached. Please retry shortly.", "instagram")
    return error_response(resp.status_code, "INSTAGRAM_API_ERROR", err_msg, "instagram")


async def resolve_youtube(client: httpx.AsyncClient, url: str) -> ResolveResponse | JSONResponse:
    video_id, kind = parse_youtube(url)
    if not video_id:
        return error_response(400, "INVALID_YOUTUBE_URL", "Could not detect a valid 11-character YouTube video ID.", "youtube")

    canonical = (
        f"https://www.youtube.com/shorts/{video_id}"
        if kind == "SHORT"
        else f"https://www.youtube.com/watch?v={video_id}"
    )

    title: Optional[str] = None
    creator: Optional[str] = None
    description: Optional[str] = None
    duration_sec: Optional[int] = None
    hashtags: list[str] = []
    primary_thumb: Optional[str] = None
    mode = "oembed_only"

    if YOUTUBE_API_KEY:
        try:
            yt_resp = await fetch_with_retry(
                client,
                "GET",
                "https://www.googleapis.com/youtube/v3/videos",
                params={"part": "snippet,contentDetails", "id": video_id, "key": YOUTUBE_API_KEY},
            )
            if yt_resp.status_code == 200:
                items = yt_resp.json().get("items") or []
                if not items:
                    return error_response(404, "VIDEO_NOT_FOUND", "YouTube video not found or is private.", "youtube")
                item = items[0]
                snippet = item.get("snippet") or {}
                details = item.get("contentDetails") or {}
                title = snippet.get("title")
                creator = snippet.get("channelTitle")
                description = snippet.get("description")
                duration_sec = parse_iso_duration(details.get("duration"))
                desc_tags = extract_hashtags(description)
                api_tags = [
                    t if t.startswith("#") else f"#{t.replace(' ', '')}"
                    for t in (snippet.get("tags") or [])
                    if isinstance(t, str) and t.strip()
                ]
                hashtags = list(dict.fromkeys(desc_tags + api_tags))
                thumbs = snippet.get("thumbnails") or {}
                for k in ("maxres", "standard", "high", "medium", "default"):
                    t_url = (thumbs.get(k) or {}).get("url")
                    if t_url and t_url.startswith("https://"):
                        primary_thumb = t_url
                        break
                mode = "youtube_data_api_v3"
            elif yt_resp.status_code == 403:
                mode = "oembed_fallback_permission"
        except httpx.HTTPError:
            mode = "oembed_fallback_error"

    if title is None:
        try:
            oe = await fetch_with_retry(
                client,
                "GET",
                "https://www.youtube.com/oembed",
                params={"url": canonical, "format": "json"},
                headers={"Accept": "application/json"},
            )
            if oe.status_code == 200:
                oe_data = oe.json()
                title = oe_data.get("title")
                creator = oe_data.get("author_name")
                primary_thumb = oe_data.get("thumbnail_url") or primary_thumb
            elif oe.status_code == 404:
                return error_response(404, "VIDEO_NOT_FOUND", "YouTube video was not found or has been removed.", "youtube")
            elif oe.status_code in (401, 403):
                return error_response(403, "PRIVATE_OR_RESTRICTED", "This YouTube video is private or blocks embedding.", "youtube")
            elif oe.status_code == 429:
                return error_response(429, "RATE_LIMITED", "YouTube temporarily rate-limited requests.", "youtube")
        except httpx.TimeoutException:
            return error_response(504, "UPSTREAM_TIMEOUT", "YouTube metadata lookup timed out.", "youtube")
        except httpx.HTTPError as exc:
            return error_response(502, "UPSTREAM_ERROR", f"Unable to reach YouTube: {exc}", "youtube")

    thumb_candidates = [
        ("yt_maxres", "Max HD (1280×720)", 1280, 720, f"https://i.ytimg.com/vi/{video_id}/maxresdefault.jpg"),
        ("yt_sd", "Standard (640×480)", 640, 480, f"https://i.ytimg.com/vi/{video_id}/sddefault.jpg"),
        ("yt_hq", "High (480×360)", 480, 360, f"https://i.ytimg.com/vi/{video_id}/hqdefault.jpg"),
        ("yt_mq", "Medium (320×180)", 320, 180, f"https://i.ytimg.com/vi/{video_id}/mqdefault.jpg"),
        ("yt_default", "Default (120×90)", 120, 90, f"https://i.ytimg.com/vi/{video_id}/default.jpg"),
    ]
    formats: list[FormatOption] = []
    for fid, label, w, h, turl in thumb_candidates:
        ok, size, _, _ = await probe_url_head(client, turl)
        if ok:
            formats.append(
                FormatOption(
                    id=fid,
                    label=label,
                    extension="jpg",
                    mimeType="image/jpeg",
                    category="THUMBNAIL",
                    url=turl,
                    width=w,
                    height=h,
                    fileSizeBytes=size,
                )
            )

    formats.extend(registry_formats_for(f"yt:{video_id}"))
    effective_thumb = (formats[0].url if formats else None) or primary_thumb or f"https://i.ytimg.com/vi/{video_id}/hqdefault.jpg"
    has_direct_stream = any(f.category in ("VIDEO", "AUDIO") for f in formats)
    notice = (
        "Authorized video & thumbnail sources ready."
        if has_direct_stream
        else "Official metadata & thumbnails ready. Direct stream downloads require an authorized source."
    )

    return ResolveResponse(
        platform="YOUTUBE",
        kind=kind,
        id=video_id,
        title=title or f"YouTube Video ({video_id})",
        creatorName=creator,
        description=description,
        hashtags=hashtags,
        durationSeconds=duration_sec,
        thumbnailUrl=effective_thumb,
        coverUrl=effective_thumb,
        officialPlaybackUrl=canonical,
        formats=[f for f in formats if validate_format_option(f)],
        notice=notice,
        providerMode=mode,
    )


async def resolve_direct_media(client: httpx.AsyncClient, url: str) -> ResolveResponse | JSONResponse:
    if not is_safe_public_https_url(url):
        return error_response(400, "UNSAFE_OR_INVALID_URL", "Only public HTTPS media URLs are permitted.", "direct_media")

    ok, size, mime, disp = await probe_url_head(client, url)
    if not ok:
        return error_response(404, "MEDIA_UNAVAILABLE", "The direct media URL could not be reached or returned an error.", "direct_media")

    raw_name = urlparse(url).path.rsplit("/", 1)[-1] or "vylo_media"
    if disp:
        m = DISP_FILENAME_RE.search(disp)
        if m:
            raw_name = m.group(1).strip()

    ext = extract_extension(raw_name) or (MIME_EXT_MAP.get(mime or "", "bin"))
    effective_mime = mime if (mime and mime != "application/octet-stream") else EXT_MIME_MAP.get(ext, "application/octet-stream")
    if effective_mime.startswith("video/"):
        category, kind = "VIDEO", "VIDEO"
    elif effective_mime.startswith("audio/"):
        category, kind = "AUDIO", "AUDIO"
    elif effective_mime.startswith("image/"):
        category, kind = "PHOTO", "PHOTO"
    else:
        return error_response(415, "UNSUPPORTED_FORMAT", f"Unsupported MIME type: {effective_mime}", "direct_media")

    clean_title = raw_name.rsplit(".", 1)[0].replace("_", " ").replace("-", " ").strip() or f"Authorized {kind.title()}"
    host = urlparse(url).hostname or "source"

    opt = FormatOption(
        id=f"direct_{ext}",
        label=f"Original {ext.upper()}",
        extension=ext,
        mimeType=effective_mime,
        category=category,
        url=url,
        fileSizeBytes=size,
    )

    return ResolveResponse(
        platform="DIRECT_MEDIA",
        kind=kind,
        title=clean_title,
        creatorName=host,
        description=f"Verified direct HTTPS {kind.lower()} source hosted on {host}.",
        thumbnailUrl=url if category == "PHOTO" else None,
        coverUrl=url if category == "PHOTO" else None,
        officialPlaybackUrl=url,
        formats=[opt] if validate_format_option(opt) else [],
        notice="Verified authorized direct HTTPS media link ready.",
        providerMode="direct_https_probe",
    )


@app.get("/")
async def root() -> dict[str, Any]:
    return {
        "service": "VYLO Smart Media Backend",
        "version": APP_VERSION,
        "status": "online",
        "docs": "/docs",
        "health": "/health",
        "config": "/api/v1/config",
        "resolve": "/api/v1/resolve?url=...",
    }


@app.get("/health")
@app.get("/api/v1/health")
async def health() -> dict[str, Any]:
    return {
        "status": "ok",
        "service": "vylo-backend",
        "version": APP_VERSION,
        "uptimeSeconds": int(time.time() - STARTED_AT),
        "cacheEntries": response_cache.size(),
        "rateLimitPerMinute": RATE_LIMIT_PER_MINUTE,
        "providers": {
            "instagram": {
                "available": True,
                "mode": "token_oembed" if INSTAGRAM_ACCESS_TOKEN else "tokenless_oembed",
                "graphVersion": META_GRAPH_VERSION,
            },
            "youtube": {
                "available": True,
                "mode": "youtube_data_api_v3" if YOUTUBE_API_KEY else "oembed_only",
                "apiKeyConfigured": bool(YOUTUBE_API_KEY),
            },
            "directMedia": {
                "available": True,
                "httpsOnly": True,
                "ssrfProtected": True,
            },
            "authorizedRegistry": {
                "configuredEntries": len(AUTHORIZED_MEDIA_REGISTRY),
            },
        },
    }


@app.get("/api/v1/providers")
async def providers() -> dict[str, Any]:
    return (await health())["providers"]


@app.get("/api/v1/config")
async def remote_config() -> dict[str, Any]:
    """Public non-secret capability configuration consumed automatically by VYLO."""
    return {
        "version": APP_VERSION,
        "cacheTtlSeconds": CACHE_TTL_SECONDS,
        "supportsTokenlessInstagram": True,
        "youtubeMetadataMode": "youtube_data_api_v3" if YOUTUBE_API_KEY else "oembed_only",
        "authorizedRegistryCount": len(AUTHORIZED_MEDIA_REGISTRY),
    }


@app.get("/api/v1/text/hashtags")
async def hashtags_endpoint(text: str = Query(..., min_length=1, max_length=10000)) -> dict[str, Any]:
    tags = extract_hashtags(text)
    mentions = extract_mentions(text)
    return {
        "hashtags": tags,
        "hashtagCount": len(tags),
        "mentions": mentions,
        "joined": " ".join(tags),
    }


@app.get("/api/v1/resolve")
async def resolve(request: Request, url: str = Query(..., min_length=8, max_length=2048)):
    client_ip = (request.client.host if request.client else "unknown")
    if not rate_limiter.allow(client_ip):
        return error_response(429, "RATE_LIMITED", "Too many requests. Please wait a minute and retry.")

    cleaned = url.strip()
    parsed = urlparse(cleaned)
    if parsed.scheme.lower() not in {"https", "http"} or not parsed.hostname:
        return error_response(400, "INVALID_URL", "Please supply a valid HTTPS URL.")

    host = parsed.hostname.lower()
    if parsed.scheme.lower() == "http" and (host in YOUTUBE_HOSTS or host in INSTAGRAM_HOSTS):
        cleaned = "https://" + cleaned[len("http://"):]

    cache_key = f"resolve:{cleaned}"
    cached = response_cache.get(cache_key)
    if cached is not None:
        return cached.model_copy(update={"cached": True})

    async with httpx.AsyncClient(
        timeout=httpx.Timeout(REQUEST_TIMEOUT),
        headers={"User-Agent": f"VYLO-Backend/{APP_VERSION}"},
    ) as client:
        if host in YOUTUBE_HOSTS:
            result = await resolve_youtube(client, cleaned)
        elif host in INSTAGRAM_HOSTS:
            result = await resolve_instagram(client, cleaned)
        else:
            result = await resolve_direct_media(client, cleaned)

    if isinstance(result, ResolveResponse):
        response_cache.set(cache_key, result)
    return result
