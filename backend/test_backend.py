"""Unit tests for VYLO FastAPI Backend v1.1.0 (zero network required for core checks)."""

import unittest
from main import (
    extract_extension,
    extract_hashtags,
    extract_mentions,
    is_safe_public_https_url,
    parse_instagram,
    parse_iso_duration,
    parse_youtube,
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


if __name__ == "__main__":
    unittest.main()
