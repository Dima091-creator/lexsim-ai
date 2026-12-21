"""Разбирает страницу документа lex.uz на разделы, статьи, части, таблицы и пометки."""
import html
import re
from html.parser import HTMLParser

SUP = str.maketrans("0123456789", "⁰¹²³⁴⁵⁶⁷⁸⁹")
UNSUP = str.maketrans("⁰¹²³⁴⁵⁶⁷⁸⁹", "0123456789")
DIV = re.compile(r"<div\b[^>]*>|</div\s*>", re.I)
CLASS = re.compile(r'<div\b[^>]*?\bclass="([^"]*)"', re.I)
CONTENT = re.compile(r'<div\b[^>]*?\bname="(?:edi)?(-?\d+)"[^>]*>', re.I)
ARTICLE = {"uz": re.compile(r"^(\d+)\s*([⁰¹²³⁴⁵⁶⁷⁸⁹]*)\s*-\s*modda\s*\.?\s*", re.I),
           "ru": re.compile(r"^Стать[яи]?\s+(\d+)\s*([⁰¹²³⁴⁵⁶⁷⁸⁹]*)\s*\.?\s*", re.I)}
LEVELS = [("section", re.compile(r"boʻlim|^раздел\b|\bраздел\.?$", re.I)), ("subsection", re.compile(r"kichik boʻlim|^подраздел\b", re.I)),
          ("chapter", re.compile(r"^[\dIVXLC⁰¹²³⁴⁵⁶⁷⁸⁹]+\s*-?\s*bob\b|^глава\b", re.I)),
          ("paragraph", re.compile(r"^\d+\s*[⁰¹²³⁴⁵⁶⁷⁸⁹]*\s*-?\s*§|^§|paragraf|параграф", re.I)),
          ("part", re.compile(r"\bqism\b|^(?:общая|особенная) часть|^часть\b", re.I))]
ORDER = {"part": 0, "section": 1, "subsection": 2, "chapter": 3, "paragraph": 4, "heading": 5}
NOTE_KIND = {"1104": "change_origin", "527": "lexuz_comment", "3934": "edition_link", "3935": "edition_link",
             "1089": "publication"}
HEADER = {"ACCEPTING_BODY", "ACT_FORM", "ACT_TITLE", "GRIF_PARLAMENT", "ACT_ESSENTIAL_ELEMENTS",
          "ACT_ESSENTIAL_ELEMENTS_NUM", "SIGNATURE"}
PART_NUMBER = re.compile(r"^(\d+[⁰¹²³⁴⁵⁶⁷⁸⁹]*[.)]|[a-zа-яёʻ‘]{1,2}\))\s")
APPENDIX = re.compile(r"APPL|ANNEX|ILOVA")


def children(markup, start):
    """Прямые потомки div, открытого перед позицией start: (открывающий тег, содержимое)."""
    depth, opened, tag = 0, 0, ""
    for match in DIV.finditer(markup, start):
        if match[0][1] != "/":
            if depth == 0:
                opened, tag = match.end(), match[0]
            depth += 1
        else:
            if depth == 0:
                return
            depth -= 1
            if depth == 0:
                yield tag, markup[opened:match.start()]


def plain(markup):
    markup = re.sub(r"<sup\b[^>]*>(.*?)</sup>", lambda m: re.sub(r"\d+", lambda d: d[0].translate(SUP), m[1]), markup,
                    flags=re.S | re.I)
    markup = re.sub(r"[ \t\r\n]+", " ", markup)
    markup = re.sub(r"<br\s*/?>|</p\s*>|</li\s*>", "\n", markup, flags=re.I)
    text = html.unescape(re.sub(r"<[^>]+>", "", markup))
    text = re.sub("[\u200b-\u200f\u202a-\u202e\u2060\ufeff\u00ad]", "", text).replace("\xa0", " ")
    lines = (re.sub(r"[ \t]+", " ", line).strip() for line in text.split("\n"))
    return "\n".join(line for line in lines if line)


class Table(HTMLParser):
    """Строки таблицы: ячейки с текстом и объединениями. Вложенная таблица остаётся текстом своей ячейки."""

    def __init__(self, markup):
        super().__init__(convert_charrefs=False)
        self.rows, self.depth, self.cell = [], 0, None
        self.feed(markup)
        self.close()
        self._finish()

    def _finish(self):
        if self.cell is not None:
            spans, pieces = self.cell
            if not self.rows:
                self.rows.append([])
            self.rows[-1].append(dict(text=plain("".join(pieces)), **spans))
            self.cell = None

    def handle_starttag(self, tag, attrs):
        if tag == "table":
            self.depth += 1
            return
        if self.depth == 1 and tag == "tr":
            self._finish()
            self.rows.append([])
        elif self.depth == 1 and tag in ("td", "th"):
            self._finish()
            spans = {name: int(value) for name, value in attrs
                     if name in ("colspan", "rowspan") and (value or "").isdigit() and int(value) > 1}
            self.cell = (spans, [])
        elif self.cell is not None:
            self.cell[1].append("<br>" if tag in ("p", "div", "tr", "br", "li") else
                                " " if tag in ("td", "th") else self.get_starttag_text())

    def handle_startendtag(self, tag, attrs):
        if self.cell is not None:
            self.cell[1].append(self.get_starttag_text())

    def handle_endtag(self, tag):
        if tag == "table":
            self._finish() if self.depth == 1 else None
            self.depth -= 1
        elif self.depth == 1 and tag in ("td", "th", "tr"):
            self._finish()
        elif self.cell is not None and tag == "sup":
            self.cell[1].append("</sup>")

    def handle_data(self, data):
        if self.cell is not None:
            self.cell[1].append(data)

    def handle_entityref(self, name):
        self.handle_data(f"&{name};")

    def handle_charref(self, name):
        self.handle_data(f"&#{name};")


def table_rows(markup):
    return [row for row in Table(markup).rows if any(cell["text"] for cell in row)]


def table_text(rows):
    """Строка таблицы — строка текста, ячейки через « | »."""
    return "\n".join(" | ".join(cell["text"].replace("\n", " / ") for cell in row) for row in rows)


def links(markup):
    found = []
    for href, text in re.findall(r'<a\b[^>]*?href="([^"]*)"[^>]*>(.*?)</a>', markup, re.S | re.I):
        target = re.search(r"/docs/(-?\d+)(?:\?ONDATE=([^#]*))?(?:#(-?\d+))?", html.unescape(href))
        if target:
            found.append(dict(target=int(target[1]), anchor=int(target[3]) if target[3] else None, text=plain(text)))
    return found


def blocks(page):
    start = re.search(r'<div\b[^>]*id="divCont"[^>]*>', page)
    for tag, inner in children(page, start.end()):
        name = CLASS.match(tag)
        name = name[1].split()[0] if name and name[1].split() else ""
        element = " lx_elem" in tag
        content = None
        for child, body in children(inner, 0):
            if CONTENT.match(child):
                content = (int(CONTENT.match(child)[1]), body)
        label = re.search(r'<label id="s(\d+)"', inner)
        yield dict(name=name, element=element, label=label[1] if label else "",
                   anchor=content[0] if content else None, markup=content[1] if content else inner)


def heading_kind(text):
    kinds = [kind for kind, pattern in LEVELS if pattern.search(text)]
    if "subsection" in kinds:
        return "subsection"
    return kinds[0] if kinds else "heading"


def language_of(page_lang, title):
    """Каракалпакский текст в разделе узбекской кириллицы узнаётся по своим буквам и окончаниям."""
    return "kaa" if re.search(r"Өзбекстан|Қарақалпақстан|O[ʻ‘']?zbekstan|Ózbekstan|Qaraqalpaqstan", title) else page_lang


UNOFFICIAL = re.compile(r"неофициальный перевод\.?\s*", re.I)
CHANGED = re.compile(r"\b(?:в редакции|введен|дополнен|изложен|исключен)", re.I)
NUMBER = r"\d+[⁰¹²³⁴⁵⁶⁷⁸⁹]*"
WHOLE = [("section", r"раздел"), ("subsection", r"подраздел"), ("chapter", r"глава"), ("paragraph", r"параграф|§")]


def unofficial_units(units, notes):
    """Номера частей документа, чей русский текст lex.uz называет неофициальным переводом.

    Пометка стоит после последней из затронутых статей и может говорить о диапазоне или о целой главе.
    """
    marked = set()
    articles = {unit["number"]: unit["order"] for unit in reversed(units) if unit["kind"] == "article"}

    def inside(order, root):
        while order is not None:
            if order == root:
                return True
            order = units[order]["parent"]
        return False

    for note in notes:
        start = UNOFFICIAL.search(note["text"])
        if not start:
            continue
        if note["unit"] is None:  # пометка ко всему документу
            return {unit["order"] for unit in units}
        marked.add(note["unit"])
        subject = CHANGED.split(note["text"][start.end():], maxsplit=1)[0][:300]
        named = re.search(r"стат[а-яё]*\s+(" + NUMBER + r"(?:\s*(?:,|и|[—–-])\s*" + NUMBER + ")*)", subject, re.I)
        if named:
            previous = None
            for mark, number in re.findall(r"(,|и|[—–-])?\s*(" + NUMBER + ")", named[1]):
                order = articles.get(number)
                if order is not None:
                    marked.add(order)
                    if mark in ("—", "–", "-") and previous is not None:
                        marked.update(unit["order"] for unit in units[previous:order] if unit["kind"] == "article")
                previous = order
            continue
        for kind, word in WHOLE:
            if re.match(word + r"\b", subject.strip(), re.I) or word.endswith("§") and subject.strip().startswith("§"):
                root = note["unit"]
                while root is not None and units[root]["kind"] != kind:
                    root = units[root]["parent"]
                if root is not None:
                    marked.update(unit["order"] for unit in units if inside(unit["order"], root))
    return marked


def parse(page, lang):
    """Возвращает словарь: title, effective, adopted, units, notes, header, unknown."""
    result = dict(title="", units=[], notes=[], header=[], other=[], okoz=[])
    units, stack, current, appendix = result["units"], [], None, None

    def open_unit(kind, text, block, **extra):
        unit = dict(kind=kind, heading=text, anchor=block["anchor"], parts=[], order=len(units),
                    parent=None, key="", number="", **extra)
        units.append(unit)
        return unit

    for block in blocks(page):
        name, markup = block["name"], block["markup"]
        if name == "INDEXES_ON_REF":
            result["okoz"] += re.findall(r'id="LBC(\d+)"', markup)
            continue
        if not block["element"]:
            text = plain(markup)
            if text:
                kind = "publication" if name == "PUBLICATION_ORIGIN" else NOTE_KIND.get(block["label"], name.lower())
                result["notes"].append(dict(unit=current["order"] if current else None, kind=kind, text=text,
                                            after_part=len(current["parts"]) if current else 0,
                                            anchor=block["anchor"], links=links(markup)))
            continue
        has_table = re.search(r"<table\b", markup, re.I)
        rows = table_rows(markup) if has_table else []
        outside = plain(re.sub(r"<table\b.*</table\s*>", " ", markup, flags=re.S | re.I)) if has_table else plain(markup)
        pictures = len(re.findall(r"<img\b", markup, re.I))
        if not rows and not outside and not pictures:
            continue
        if name in HEADER and not rows:
            if name == "ACT_TITLE" and not result["title"]:
                result["title"] = outside.replace("\n", " ")
            result["header"].append(dict(kind=name.lower(), text=outside, anchor=block["anchor"]))
            continue
        flat = outside.replace("\n", " ")
        if name == "CLAUSE_DEFAULT":
            number = ARTICLE[lang].match(flat)
            current = open_unit("article" if number else "clause", flat, block)
            if number:
                current["number"] = number[1] + number[2]
                current["key"] = number[1] + ("^" + number[2].translate(UNSUP) if number[2] else "")
                current["heading"] = flat[number.end():].strip()
            current["parent"] = stack[-1]["order"] if stack else appendix
            continue
        if name.startswith("TEXT_HEADER") or APPENDIX.search(name):
            if APPENDIX.search(name):
                if current and current["kind"] == "appendix" and not current["parts"]:
                    current["heading"] += " " + flat
                    continue
                current, stack = open_unit("appendix", flat, block), []
                appendix = current["order"]
                continue
            kind = heading_kind(flat)
            while stack and ORDER[stack[-1]["kind"]] >= ORDER[kind]:
                stack.pop()
            current = open_unit(kind, flat, block)
            current["parent"] = stack[-1]["order"] if stack else appendix
            stack.append(current)
            continue
        if current is None:
            current = open_unit("preamble", "", block)
        if name not in ("ACT_TEXT", "TABLE_STD", "FOOTNOTE", "BY_DEFAULT"):
            result["other"].append(name)
        number = PART_NUMBER.match(flat)
        if outside or pictures and not rows:
            current["parts"].append(dict(kind="footnote" if name == "FOOTNOTE" else "text", text=outside,
                                         number=number[1] if number else "", rows=None, pictures=pictures,
                                         anchor=block["anchor"], block=name, links=links(markup)))
        if rows:
            current["parts"].append(dict(kind="table", text=table_text(rows), number="", rows=rows,
                                         pictures=0 if outside else pictures, anchor=block["anchor"], block=name,
                                         links=[] if outside else links(markup)))
    head = page[:page.index('id="divCont"')]
    title = re.search(r"<title>(.*?)</title>", page, re.S)
    adopted = re.search(r"(\d\d)\.(\d\d)\.(\d{4})\.", html.unescape(title[1])) if title else None
    result["adopted"] = f"{adopted[3]}-{adopted[2]}-{adopted[1]}" if adopted else ""
    effective = re.search(r"(?:Kuchga kirish sanasi|Дата вступления в силу)\s*(\d\d)\.(\d\d)\.(\d{4})", plain(head))
    result["effective"] = f"{effective[3]}-{effective[2]}-{effective[1]}" if effective else ""
    result["lang"] = language_of(lang, result["title"])
    result["unofficial"] = unofficial_units(units, result["notes"]) if lang == "ru" else set()
    return result
