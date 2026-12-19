"""Unit tests for VYLO FastAPI Backend v1.2.0 (zero network required for core checks)."""

import time
import unittest
from main import (
    FormatOption,
    SlidingRateLimiter,
    TTLCache,
    extract_extension,
    extract_hashtags,
    extract_mentions,
    is_safe_public_https_url,
    parse_instagram,
    parse_iso_duration,
    parse_youtube,
    validate_format_option,
)


class BackendLogicTest(unittest.TestCase):
    def test_youtube_url_parsing(self):
        self.assertEqual(parse_youtube("https://www.youtube.com/watch?v=jNQXAC9IVRw"), ("jNQXAC9IVRw", "VIDEO"))
        self.assertEqual(parse_youtube("https://youtu.be/dQw4w9WgXcQ"), ("dQw4w9WgXcQ", "VIDEO"))
        self.assertEqual(parse_youtube("https://youtube.com/shorts/abcdefghijk"), ("abcdefghijk", "SHORT"))
        self.assertIsNone(parse_youtube("https://www.youtube.com/watch?v=bad")[0])

    def test_instagram_url_parsing(self):
        self.assertEqual(parse_instagram("https://www.instagram.com/reel/CxYz123AbCd/"), ("CxYz123AbCd", "REEL"))
        self.assertEqual(parse_instagram("https://instagram.com/p/B12345_abc/"), ("B12345_abc", "PHOTO"))
        self.assertEqual(parse_instagram("https://www.instagram.com/creator/reel/AbCdEfGh123/"), ("AbCdEfGh123", "REEL"))

    def test_ssrf_guard(self):
        self.assertFalse(is_safe_public_https_url("http://example.com/file.mp4"))
        self.assertFalse(is_safe_public_https_url("https://localhost/video.mp4"))
        self.assertFalse(is_safe_public_https_url("https://127.0.0.1/secret"))
        self.assertFalse(is_safe_public_https_url("https://169.254.169.254/latest/meta-data/"))
        self.assertFalse(is_safe_public_https_url("https://10.0.0.5/internal.mp4"))
        self.assertFalse(is_safe_public_https_url("https://192.168.1.1/file.mp4"))
        self.assertTrue(is_safe_public_https_url("https://i.ytimg.com/vi/jNQXAC9IVRw/hqdefault.jpg"))

    def test_hashtags_and_mentions_unicode(self):
        text = "Amazing sunset #Travel #سفر #Travel @suhail.butt #여행"
        tags = extract_hashtags(text)
        self.assertIn("#Travel", tags)
        self.assertIn("#سفر", tags)
        self.assertIn("#여행", tags)
        self.assertEqual(tags.count("#Travel"), 1)
        self.assertEqual(extract_mentions(text), ["@suhail.butt"])

    def test_iso_duration_and_extension(self):
        self.assertEqual(parse_iso_duration("PT1H2M5S"), 3725)
        self.assertEqual(parse_iso_duration("PT45S"), 45)
        self.assertIsNone(parse_iso_duration("invalid"))
        self.assertEqual(extract_extension("/videos/clip.mp4"), "mp4")
        self.assertIsNone(extract_extension("/page"))

    def test_ttl_cache_eviction_and_expiry(self):
        cache = TTLCache(max_entries=2, ttl_seconds=1)
        cache.set("a", 1)
        cache.set("b", 2)
        cache.set("c", 3)
        self.assertIsNone(cache.get("a"))  # evicted
        self.assertEqual(cache.get("b"), 2)
        time.sleep(1.05)
        self.assertIsNone(cache.get("b"))  # expired

    def test_rate_limiter_enforces_window(self):
        limiter = SlidingRateLimiter(limit_per_minute=2)
        self.assertTrue(limiter.allow("1.2.3.4", now=100.0))
        self.assertTrue(limiter.allow("1.2.3.4", now=110.0))
        self.assertFalse(limiter.allow("1.2.3.4", now=120.0))
        self.assertTrue(limiter.allow("1.2.3.4", now=161.0))

    def test_format_validation(self):
        good = FormatOption(
            id="mp4_720", label="720p", extension="mp4",
            mimeType="video/mp4", category="VIDEO", url="https://cdn.example.com/v.mp4"
        )
        bad_http = FormatOption(
            id="mp4_http", label="720p", extension="mp4",
            mimeType="video/mp4", category="VIDEO", url="http://cdn.example.com/v.mp4"
        )
        self.assertTrue(validate_format_option(good))
        self.assertFalse(validate_format_option(bad_http))


if __name__ == "__main__":
    unittest.main()
