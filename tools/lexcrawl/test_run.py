"""Ночная загрузка целиком на подставном сайте, без сети."""
import contextlib
import io
import json
import re
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import check as check_module
import fetch
import run
from net import NotFound, Stop, TimeUp
from test_parse import TABLE, block, note


def document(number, *items, ru=None):
    switch = f'''<div onclick="openUrl('/uz/docs/{ru}')" title="На русском"></div>''' if ru else ""
    return (f"<title>&nbsp; 30.04.1998.&nbsp;X</title>{switch}<div class=\"lx_date_selected x\">01.02.2026</div>"
            '<div id="divCont">' + block("ACT_TITLE", number * 100, "Nom") + "".join(items) + "</div></body></html>")


def decree(number, ru=None):
    """Указ без статей: текст, таблица с текстом вокруг, подпись, приложение."""
    return document(number, block("ACT_TEXT", number * 100 + 1, f"{number}. Belgilansin: <b>band</b> bir."),
                    note(1104, "(1-band Farmon tahririda)", "CHANGES_ORIGINS"),
                    block("TABLE_STD", number * 100 + 2, "Oldin " + TABLE + " keyin"), block("SIGNATURE", number * 100 + 3, "Prezident"),
                    block("APPL_BANNER", number * 100 + 4, "1-ILOVA"), block("ACT_TEXT", number * 100 + 5, "Nizom matni."), ru=ru)


def code(number, word, ru=None):
    return document(number, block("CLAUSE_DEFAULT", number * 100 + 1, word), block("ACT_TEXT", number * 100 + 2, f"Matn {number}."), ru=ru)


def listing(*rows):
    body = "".join(f'<tr class="dd-table__main-item"><i class="status_code_y"></i><a class="lx_link " href="/uz/docs/{number}">{title}</a>'
                   f'<span class="badge badge-nine">{source}, 01.02.2026 yildagi 5-son</span></tr>' for number, title, source in rows)
    return f'<div class="refind__result-export__title mb-3">{len(rows)} hujjat topildi</div><table>{body}</table>'


LAWS = [(-20, "Talim", "Qonuni"), (-21, "Bitimni ratifikatsiya qilish", "Qonuni"), (-22, "Oʻzgartirish", "Qonuni")]

COURT = [(-30, "Amaliyot", "Oliy sudi Plenumining qarori"), (-31, "Xat", "Oliy sudining xati")]


class Site:
    pause, events, requests = 2.5, [], 0

    def __init__(self, limit=10 ** 6, broken=()):
        self.asked, self.limit, self.broken = [], limit, broken

    def get(self, url, form=None):
        if len(self.asked) >= self.limit:
            raise TimeUp
        self.asked.append(url)
        if "search/nat" in url:
            rows = LAWS[2:] if "minor=Y" in url else LAWS if "form_id=3968" in url else COURT
            return listing(*rows), url
        number = int(re.search(r"docs/(-?\d+)", url)[1])
        if number in self.broken:
            raise NotFound(url)
        if "/ru/" in url:
            return (code(number, "Статья 1. Имя") if number < 200 else decree(number)), url
        return (code(number, "1-modda. Nom", ru=-number) if number > -40 else decree(number, ru=-number + 200)), url


class RunTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.data = Path(folder.name)
        for name, value in dict(DATA=self.data, RAW=self.data / "raw", MANIFEST=self.data / "manifest.jsonl",
                                DOCS=self.data).items():
            patch = mock.patch.object(fetch, name, value)
            patch.start()
            self.addCleanup(patch.stop)
        (self.data / "lists").mkdir()
        self.save("A", [-10, -11])
        self.save("D", [-40, -41, -42])

    def save(self, level, numbers):
        rows = [dict(lex_id=number, title="Nom", status="Y", requisites="Prezidentining Farmoni, 01.02.2026 yildagi PF-5-son",
                     form_id=3964 if level == "A" else None) for number in numbers]
        (self.data / f"lists/{level}.json").write_text(json.dumps(dict(checked="x", rows=rows)), encoding="utf-8")

    def work(self, site, plan=run.ALL):
        with contextlib.redirect_stdout(io.StringIO()) as out:
            run.work(site, plan)
        return out.getvalue()

    def result(self, level):
        return json.loads((self.data / f"reports/{level}.json").read_text(encoding="utf-8"))

    def test_all_levels_pass_and_second_start_asks_nothing(self):
        self.work(Site())
        for level, acts in dict(A=2, B=3, C=1, D=3).items():
            saved = self.result(level)
            self.assertEqual((saved["errors"], saved["facts"]["актов"]), ([], acts), level)
            self.assertEqual(saved["facts"]["сверка: совпало"], acts)
        self.assertEqual(self.result("B")["facts"]["hidden"], 2)
        self.assertIn("## D.", (self.data / "LEXDB_LEVELS.md").read_text(encoding="utf-8"))
        again = Site()
        self.work(again)
        self.assertEqual(again.asked, [])

    def test_time_is_up_then_continues_without_repeating(self):
        site = Site(limit=13)
        with self.assertRaises(TimeUp):
            self.work(site)
        rest = Site()
        self.work(rest)
        pages = [url for url in site.asked + rest.asked if "/docs/" in url]
        copies = sum(len(list((self.data / "check" / level).glob("*"))) for level in "ABCD")
        self.assertEqual(len(pages), len(set(pages)) + copies)

    def test_bad_document_fails_small_level(self):
        with self.assertRaises(Stop) as stopped:
            self.work(Site(broken=(-11,)))
        self.assertIn("проверка уровня A", str(stopped.exception))
        self.assertFalse((self.data / "lists/B.json").exists())

    def test_deferred_document_does_not_stop_and_is_not_asked(self):
        with mock.patch.object(fetch, "deferred", lambda: {-11: "только PDF"}), mock.patch.object(check_module, "deferred", lambda: {-11: "только PDF"}):
            site = Site()
            self.work(site)
        saved = self.result("A")
        self.assertEqual(([], 1, 1), (saved["errors"], saved["facts"]["актов"], saved["facts"]["отложено"]))
        self.assertIn("-11: отложен. только PDF", saved["warnings"])
        self.assertFalse([url for url in site.asked if url.endswith("-11")])

    def test_three_refusals_in_a_row_stop(self):
        self.save("A", [-10, -11, -12, -13])
        site = Site(broken=(-10, -11, -12, -13))
        with self.assertRaises(Stop) as stopped:
            self.work(site)
        self.assertIn("три документа подряд", str(stopped.exception))
        self.assertEqual(len(site.asked), 3)

    def test_new_edition_is_taken_under_its_own_name(self):
        rules = dict(laws={"Труд": [["mehnatni muhofaza", "Об охране труда"], ["garov", "О залоге"]]}, keep_ids=[], not_a_law_text="ozgartish",
                     new_editions={"-5": ["Труд", "Mehnatni muhofaza qilish toʻgʻrisida", "Об охране труда"]})
        rows = [dict(lex_id=-5, title="“Mehnatni muhofaza qilish toʻgʻrisida”gi Qonunga oʻzgartish kiritish haqida"),
                dict(lex_id=-6, title="“Garov toʻgʻrisida”gi Qonunga oʻzgartish kiritish haqida")]
        chosen, absent = run.choose_laws(rows, rules)
        self.assertEqual([(-5, "Mehnatni muhofaza qilish toʻgʻrisida")], [(row["lex_id"], row["name_uz"]) for row in chosen])
        self.assertEqual(["Труд: О залоге"], absent)

    def test_demo_set_is_separate_from_the_full_base(self):
        laws = [(-20, "Taʼlim toʻgʻrisida", "Qonuni"), (-21, "Reklama toʻgʻrisida", "Qonuni"), (-22, "Ipoteka toʻgʻrisida", "Qonuni"),
                (-23, "Notariat toʻgʻrisida", "Qonuni"), (-24, "Sudlar toʻgʻrisida", "Qonuni"), (-25, "Paxta toʻgʻrisida", "Qonuni"),
                (-26, "“Reklama toʻgʻrisida”gi Qonunga oʻzgartirish kiritish haqida", "Qonuni")]
        court = [(-30 - n, f"Aliment {n}", "Oliy sudi Plenumining qarori") for n in range(5)] + [
            (-36, "Firibgarlikka oid ishlar", "Oliy sudi Plenumining qarori"), (-37, "Aliment", "Oliy sudining xati")]
        with mock.patch.dict(globals(), LAWS=laws, COURT=court):
            site = Site()
            self.work(site, run.FOR_JURY)
        self.assertFalse([url for url in site.asked if re.search(r"docs/-(25|26|36|37|4\d)$", url)])
        for level, acts in dict(A=2, B=5, C=5).items():
            saved = self.result("demo_" + level)
            self.assertEqual((saved["errors"], saved["facts"]["актов"]), ([], acts), level)
        self.assertTrue((self.data / "lexsim_demo.sqlite").exists())
        self.assertFalse((self.data / "lexsim_full.sqlite").exists())
        self.assertFalse((self.data / "lists/B.json").exists())

    def test_lost_text_is_an_error(self):
        def losing(page, lang):
            result = parse(page, lang)
            result["units"][-1]["parts"] = result["units"][-1]["parts"][:-1]
            return result
        from parse import parse
        with mock.patch("build.parse", losing), self.assertRaises(Stop):
            self.work(Site())


if __name__ == "__main__":
    unittest.main()
