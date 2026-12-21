import re
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import fetch
from fetch import counter, edition_of, languages, next_target, parse_rows, parse_tree, read_list
from net import Stop
from parse import parse, table_rows, table_text


def block(name, anchor, markup):
    menu = '<div class="lx_elem2"><div class="lx_elem3"><span><img src="/img/cmt.svg" />Hujjatga taklif yuborish</span></div></div>'
    return f'<div class="{name} lx_elem" onmousemove="x">{menu}<div name="{anchor}" id="{anchor}">{markup}</div></div>'


def note(label, text, name="COMMENT"):
    return f'<div class="{name} lx_no_select"><label id="s{label}"></label><div name="edi-5" id="edi-5">{text}</div></div>'


def page(*items):
    return ("<title>&nbsp; 30.04.1998.&nbsp;X</title><div>Kuchga kirish sanasi</div><div>01.09.1998</div>"
            '<div id="divCont" style="a">' + "".join(items) + "</div><div>хвост</div></html>")


TABLE = ('<table><tr><td rowspan="2">Yosh</td><td>Staj<br>yil</td></tr><tr><td>2<sup>1</sup></td></tr>'
         '<tr><td>a<table><tr><td>ichki</td></tr></table></td><td>&nbsp;</td></tr></table>')


class ParseTest(unittest.TestCase):
    def parsed(self):
        return parse(page(
            block("ACT_TITLE", -1, "Kodeks"), block("TEXT_HEADER_DEFAULT", -2, "I BOʻLIM. UMUMIY"),
            block("TEXT_HEADER_DEFAULT", -3, "1-bob. Asosiy"),
            block("CLAUSE_DEFAULT", -4, "8<sup>1</sup>-modda. Nom "), block("ACT_TEXT", -5, "Matn bir."),
            note(3934, '<a href="/uz/docs/-9?ONDATE=01.01.2020 00#-7">Oldingi</a> tahrirga qarang.'),
            block("ACT_TEXT", -6, 'Matn <a href="/uz/docs/-9#-7">ikki</a>.'), block("TABLE_STD", -7, TABLE),
            note(1104, "(8-modda Qonun tahririda)", "CHANGES_ORIGINS"),
            block("APPL_BANNER", -8, "1-ilova"), block("ACT_TEXT", -9, "Ilova matni")), "uz")

    def test_notes_are_not_in_article_text(self):
        result = self.parsed()
        article = next(unit for unit in result["units"] if unit["kind"] == "article")
        text = "\n".join(part["text"] for part in article["parts"])
        self.assertNotIn("tahri", text)
        self.assertNotIn("taklif", text)
        self.assertEqual([item["kind"] for item in result["notes"]], ["edition_link", "change_origin"])
        self.assertTrue(all(item["unit"] == article["order"] for item in result["notes"]))

    def test_article_number_chapter_and_links(self):
        units = self.parsed()["units"]
        article = next(unit for unit in units if unit["kind"] == "article")
        self.assertEqual((article["key"], article["number"], article["heading"]), ("8^1", "8¹", "Nom"))
        chapter = units[article["parent"]]
        self.assertEqual((chapter["kind"], units[chapter["parent"]]["kind"]), ("chapter", "section"))
        self.assertEqual(article["parts"][1]["links"], [dict(target=-9, anchor=-7, text="ikki")])

    def test_russian_heading_with_site_typo(self):
        # Так напечатано на странице русского ГПК.
        unit = parse(page(block("CLAUSE_DEFAULT", 1, "Стать 419<sup>25</sup>. Сроки рассмотрения жалобы")), "ru")["units"][0]
        self.assertEqual((unit["kind"], unit["key"], unit["heading"]), ("article", "419^25", "Сроки рассмотрения жалобы"))

    def test_table_keeps_rows_and_appendix_is_separate(self):
        units = self.parsed()["units"]
        table = next(part for unit in units for part in unit["parts"] if part["kind"] == "table")
        self.assertEqual(table["text"], "Yosh | Staj / yil\n2¹\na / ichki | ")
        self.assertEqual(table["rows"][0][0]["rowspan"], 2)
        self.assertEqual((units[-1]["kind"], units[-1]["parts"][0]["text"]), ("appendix", "Ilova matni"))

    def test_russian_number_and_dates(self):
        result = parse(page(block("CLAUSE_DEFAULT", -4, "Статья 12<sup>3</sup>. Имя")), "ru")
        self.assertEqual(result["units"][0]["key"], "12^3")
        self.assertEqual((result["adopted"], result["effective"]), ("1998-04-30", "1998-09-01"))

    def marked(self, *items):
        result = parse(page(*items), "ru")
        return {unit["number"] or unit["kind"] for unit in result["units"] if unit["order"] in result["unofficial"]}

    def test_unofficial_translation_covers_article_range_and_chapter(self):
        def article(number):
            return block("CLAUSE_DEFAULT", number, f"Статья {number}. Имя") + block("ACT_TEXT", 100 + number, "Текст.")

        def translated(subject):
            return note(527, f"Неофициальный перевод. {subject} Законом Республики Узбекистан от 1 июля 2026 года № ЗРУ-1.")

        one = translated("Часть первая статьи 2 в редакции")
        self.assertEqual(self.marked(article(1), article(2), one, article(3)), {"2"})
        self.assertEqual(self.marked(article(1), article(2), article(3), article(4), translated("Статьи 2 — 4 введены")), {"2", "3", "4"})
        self.assertEqual(self.marked(article(1), article(2), article(3), translated("Статьи 1 и 3 введены")), {"1", "3"})
        chapters = block("TEXT_HEADER_DEFAULT", 50, "Глава 1. А"), article(1), block("TEXT_HEADER_DEFAULT", 51, "Глава 2. Б"), article(2), article(3)
        self.assertEqual(self.marked(*chapters, translated("Глава 2 введена")), {"chapter", "2", "3"})
        self.assertEqual(self.marked(article(1), note(527, "См. статью 1")), set())

    def test_karakalpak_is_marked(self):
        self.assertEqual(parse(page(block("ACT_TITLE", -1, "Өзбекстан Республикасының Сайлаў кодекси")), "uz")["lang"], "kaa")


class FetchTest(unittest.TestCase):
    def test_edition_suffix_and_languages(self):
        text = ('<div class="x lx_date_selected stopProp">12.09.2026 02</div>'
                '''<div onclick="openUrl('/uz/docs/104723')" title="На русском"></div>'''
                '''<div onclick="openUrl('/uz/docs/-104720')" title="O'zbekcha"></div><div id="divCont">''')
        self.assertEqual(edition_of(text), "2026-09-12_02")
        self.assertEqual(languages(text), dict(ru=104723, uz=-104720))

    def test_document_is_complete_when_scripts_follow_html(self):
        text = '<div id="divCont">x</div></body></html>' + "<script>1</script>" * 800
        self.assertTrue(fetch.complete(text))
        self.assertFalse(fetch.complete('<div id="divCont">обрыв'))
        self.assertFalse(fetch.complete("<html>404</html>"))

    def test_list_row(self):
        row = ('<tr class="dd-table__main-item"><i class="fa status_code_y"></i><a class="lx_link " href="/uz/docs/-5" '
               'target="_blank">Nom</a><span class="badge badge-nine">Qonun, 1-son</span></tr>')
        self.assertEqual(parse_rows(row), [dict(lex_id=-5, title="Nom", status="Y", requisites="Qonun, 1-son")])

    def test_tree_parents(self):
        item = '<div class="stm_item lvl_{}" id="okoz_1_{}"><div><label for="q">N{}</label></div>'
        tree = parse_tree(item.format(1, 10, 1) + item.format(2, 11, 2) + item.format(2, 12, 3) + item.format(1, 20, 4))
        self.assertEqual({node: value[2] for node, value in tree.items()}, {10: None, 11: 10, 12: 10, 20: None})


FIXTURES = Path(__file__).resolve().parent / "fixtures"


def saved(name):
    return (FIXTURES / f"{name}.html").read_text(encoding="utf-8")


def without_counter(page):
    return re.sub(r'(class="refind__result-export__title mb-3">)[^<]*', r"\1 ", page)


class Pages:
    """Отдаёт заготовленные страницы по очереди и помнит отправленные формы."""

    def __init__(self, *pages):
        self.pages, self.forms = list(pages), []

    def get(self, url, form=None):
        self.forms.append(form)
        return self.pages.pop(0), url


class ListTest(unittest.TestCase):
    """Образцы — настоящие страницы lex.uz от 20.12.2026, сокращённые до счётчика, двух строк и кнопок."""

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        patch = mock.patch.object(fetch, "DATA", Path(folder.name))
        patch.start()
        self.addCleanup(patch.stop)
        self.folder = Path(folder.name)

    def test_counter_ignores_mobile_titles(self):
        self.assertEqual([counter(saved(name)) for name in ("codes_uz", "codes_ru", "laws_uz")], [20, 20, 1270])

    def test_one_page_without_counter_does_not_crash(self):
        client = Pages(without_counter(saved("codes_uz")))
        self.assertIsNone(counter(client.pages[0]))
        self.assertEqual(len(read_list(client, dict(form_id=4131))), 2)
        self.assertEqual(len(list((self.folder / "lists/html").glob("*.html"))), 1)

    def test_without_counter_reads_until_page_repeats(self):
        first = without_counter(saved("laws_uz"))
        second = re.sub(r"-86\d+", "-5", first, count=0)
        rows = read_list(Pages(first, second, second), dict(form_id=3968))
        self.assertEqual(len(rows), 3)

    def test_next_page_button(self):
        page = saved("laws_uz")
        self.assertEqual(next_target(page, 2), "ucFoundActsControl$rptPaging$ctl01$lbPaging")
        self.assertEqual(next_target(page, 11), "ucFoundActsControl$LinkButton1")
        self.assertIsNone(next_target(saved("codes_uz"), 2))

    def test_empty_result_and_strange_page(self):
        self.assertEqual(read_list(Pages(saved("nothing")), dict(okoz=1)), [])
        with self.assertRaises(Stop):
            read_list(Pages("<html>техработы</html>"), dict(okoz=1))

    def test_incomplete_list_stops(self):
        with self.assertRaises(Stop):
            read_list(Pages(saved("codes_uz")), dict(form_id=3964))


if __name__ == "__main__":
    unittest.main()
