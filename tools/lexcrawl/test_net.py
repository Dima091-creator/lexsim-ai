"""python -X utf8 -m unittest discover -s tools/lexcrawl"""
import email.message
import http.client
import io
import os
import unittest
import urllib.error
from unittest import mock

from net import CONTACT, Client, Stop, user_agent


class Reply(io.BytesIO):
    headers = {}

    def geturl(self):
        return "https://lex.uz/x"


class FakeSite:
    """Ответы по очереди: число — код ошибки, строка — страница, пара — с временем ответа. Часы условные."""

    def __init__(self, *answers):
        self.answers, self.now, self.starts = list(answers), 0.0, []

    def open(self, request, timeout):
        self.starts.append(self.now)
        answer = self.answers.pop(0)
        answer, cost = answer if isinstance(answer, tuple) else (answer, 0.1)
        self.now += cost
        if isinstance(answer, Exception):
            raise answer
        if isinstance(answer, int):
            raise urllib.error.HTTPError("u", answer, "", email.message.Message(), None)
        return Reply(answer.encode())

    def sleep(self, seconds):
        self.now += seconds

    def client(self, **options):
        return Client("agent", opener=self, sleep=self.sleep, clock=lambda: self.now, **options)

    def gaps(self):
        return [b - a for a, b in zip(self.starts, self.starts[1:])]


class NetTest(unittest.TestCase):
    def test_no_contact_no_start(self):
        with mock.patch.dict(os.environ, {CONTACT: ""}), self.assertRaises(SystemExit):
            user_agent()

    def test_pause_never_below_two_seconds(self):
        site = FakeSite("a", "b", "c")
        client = site.client(pause=0)
        for _ in range(3):
            client.get("https://lex.uz/x")
        self.assertTrue(all(gap >= 2.0 for gap in site.gaps()), site.gaps())

    def test_retries_three_times_with_growing_pause(self):
        site = FakeSite(503, 429, 500, 503, "не дойдёт")
        with self.assertRaises(Stop):
            site.client().get("https://lex.uz/x")
        self.assertEqual(len(site.starts), 4)
        self.assertTrue(all(b > a for a, b in zip(site.gaps(), site.gaps()[1:])), site.gaps())

    def test_broken_reply_is_retried(self):
        site = FakeSite(http.client.IncompleteRead(b""), ConnectionResetError(), "целая")
        self.assertEqual(site.client().get("https://lex.uz/x")[0], "целая")

    def test_refusal_stops_at_once(self):
        site = FakeSite(403, "нет")
        with self.assertRaises(Stop):
            site.client().get("https://lex.uz/x")
        self.assertEqual(len(site.starts), 1)

    def test_slow_site_raises_pause_then_stops(self):
        site = FakeSite(*[("x", 0.3)] * 20, *[("x", 9.0)] * 200)
        client = site.client()
        with self.assertRaises(Stop):
            for _ in range(220):
                client.get("https://lex.uz/x")
        self.assertGreater(client.pause, 2.5)

    def test_part_is_limited_to_three_hours(self):
        site = FakeSite("a", "b")
        client = site.client(hours=50)
        client.get("https://lex.uz/x")
        site.now += 3 * 3600
        with self.assertRaises(Stop):
            client.get("https://lex.uz/x")


if __name__ == "__main__":
    unittest.main()
