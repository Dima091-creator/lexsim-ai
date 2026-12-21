"""python -X utf8 tools/asr/test_asr.py"""
import unittest

from norm import normalize, script
from score import percentile, rate


class Normalize(unittest.TestCase):
    def same(self, *variants, lang="uz"):
        results = {normalize(text, lang) for text in variants}
        self.assertEqual(1, len(results), results)

    def test_all_apostrophes_are_one(self):
        self.same("Oʻgʻlim taʼmir", "O'g'lim ta'mir", "O‘g‘lim ta’mir", "O`g`lim ta`mir")

    def test_quotes_are_not_apostrophes(self):
        self.same("'Salom', dedi", "salom dedi", "«Salom», dedi")

    def test_cyrillic_follows_official_table(self):
        self.assertEqual("yer egasi bo'shatdi", normalize("Ер эгаси бўшатди", "uz"))
        self.assertEqual("aliment to'lamayapti", normalize("Алимент тўламаяпти", "uz"))
        self.assertEqual("poyezd ta'mir konsert militsiya sirk", normalize("поезд таъмир концерт милиция цирк", "uz"))
        self.assertEqual("g'isht qishloq hovli xo'jayin", normalize("ғишт қишлоқ ҳовли хўжайин", "uz"))

    def test_russian_keeps_its_letters(self):
        self.assertEqual("еще три недели", normalize("Ещё 3 недели!", "ru"))

    def test_numbers_become_words(self):
        self.same("Men 59 yoshdagi erkakman", "men ellik to'qqiz yoshdagi erkakman")
        self.same("30 kilometrga", "o‘ttiz kilometrga")
        self.same("3ta bola", "uchta bola")
        self.same("161-modda", "bir yuz oltmish birinchi modda")
        self.same("20-modda", "yigirmanchi modda")
        self.same("150 000 so'm", "150000 so'm", "bir yuz ellik ming so'm")
        self.same("30%", "o'ttiz foiz")
        self.same("2 500 000", "ikki million besh yuz ming")
        self.same("21 день", "двадцать один день", lang="ru")

    def test_script(self):
        self.assertEqual("латиница", script("Ish haqi 30"))
        self.assertEqual("кириллица", script("Иш ҳақи"))
        self.assertEqual("смесь", script("Ish ҳақи"))
        self.assertEqual("пусто", script(" 12 "))


class Eleven(unittest.TestCase):
    def test_request_without_network(self):
        import numpy as np
        import run

        class Fake:
            def post(self, url, data, files, timeout):
                self.url, self.data, self.files = url, data, files
                return type("Reply", (), {"status_code": 200, "json": lambda _: {"text": " Ish haqi "}})()

        fake, pcm = Fake(), np.array([1, -2], np.int16)
        self.assertEqual("Ish haqi", run.eleven("elevenlabs-hint", fake)(pcm, "uz")[0])
        self.assertEqual("https://api.elevenlabs.io/v1/speech-to-text", fake.url)
        self.assertIn(("language_code", "uzb"), fake.data)
        self.assertIn(("keyterms", "aliment"), fake.data)
        self.assertEqual(b"\x01\x00\xfe\xff", fake.files["file"][1])
        run.eleven("elevenlabs-hint", fake)(pcm, "ru")
        self.assertNotIn("keyterms", dict(fake.data))
        self.assertIn(("language_code", "rus"), fake.data)
        run.eleven("elevenlabs", fake)(pcm, "uz")
        self.assertNotIn("keyterms", dict(fake.data))

    def test_cloud_needs_flag(self):
        import subprocess, sys
        done = subprocess.run([sys.executable, "-B", "-X", "utf8", str(__import__("pathlib").Path(__file__).with_name("run.py")), "elevenlabs"], capture_output=True, text=True, encoding="utf-8")
        self.assertIn("--cloud", done.stderr)


class Score(unittest.TestCase):
    def test_rate_is_weighted_by_length(self):
        rows = [("bir ikki uch tort", "bir ikki uch tort"), ("bir", "besh")]
        self.assertAlmostEqual(0.2, rate(rows)[0])

    def test_empty_answer_is_full_error(self):
        self.assertEqual((1.0, 1.0), rate([("bir ikki", "")]))

    def test_percentile(self):
        self.assertEqual(95, percentile(list(range(1, 101)), 95))
        self.assertEqual(7, percentile([7], 95))


if __name__ == "__main__":
    unittest.main()
