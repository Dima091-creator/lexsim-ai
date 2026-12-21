"""Проверяет собранную базу: полнота, пометки, таблицы, пары uz/ru, сверка со второй копией страниц, прежняя база.

    python -X utf8 tools/lexcrawl/check.py --level A     # без --level проверяет все загруженные уровни

Ошибка — сбой загрузки или разбора. Замечание — расхождение на самом lex.uz, оно не мешает идти дальше.
"""
import argparse
import json
import random
import re
import sqlite3
from collections import Counter
from html.parser import HTMLParser
from pathlib import Path

from build import DEMO as DEMO_LISTS, LEVELS
from fetch import deferred, edition_of
from net import DATA, ROOT
from parse import HEADER, plain

NOTE_LIKE = re.compile(r"^\((?:[^()]|\([^()]*\))*(?:asosan|tahririda|tahriri|Qonuniga muvofiq|milliy bazasi|Axborotnoma|toʻplami|"
                       r"в редакции|введен|исключен|Национальная база|СЗ РУ|Ведомости|утратил)(?:[^()]|\([^()]*\))*\)\.?$|"
                       r"tahrirga qarang|См\. (?:предыдущую|следующую) редакцию|LexUZ sharhi|Комментарий LexUz", re.M | re.I)
DEMO = [(-6257288, "408"), (-180552, "611"), (-104720, "99")]
ELEMENT = re.compile(r'<div class="(ACT_TEXT|FOOTNOTE|BY_DEFAULT|TABLE_STD|TEXT_HEADER_DEFAULT|CLAUSE_DEFAULT) lx_elem"[^>]*>.*?'
                     r'<div name="-?\d+" id="-?\d+"[^>]*>(.*?)</div></div>', re.S)
SHARE = 0.01  # больше стольких плохих документов на уровне — сбой, а не отдельный случай
VOID = {"br", "img", "col", "input", "hr", "meta", "link"}


class Visible(HTMLParser):
    """Независимый от parse.py способ: видимый текст статьи (anchor) или всего документа (anchor=None)."""

    SKIP = {"lx_elem2", "COMMENT", "COMMENTLEXUZ", "CHANGES_ORIGINS", "INDEXES_ON_REF", "PUBLICATION_ORIGIN"}
    EDGE = ("CLAUSE_DEFAULT", "TEXT_HEADER", "SIGNATURE")

    def __init__(self, anchor):
        super().__init__()
        self.anchor, self.on, self.done, self.skip, self.text = anchor, False, False, 0, []
        self.depth, self.block = 0, None

    def handle_starttag(self, tag, attrs):
        if tag == "table" and self.block:
            self.block["table"] = True
        if self.done or tag != "div":
            return
        self.depth += 1
        values = dict(attrs)
        classes = (values.get("class") or "").split()
        if self.skip:
            self.skip += 1
        elif self.SKIP & set(classes):
            self.skip = 1
        elif self.anchor is None:
            if not self.block and "lx_elem" in classes:
                self.block = dict(name=classes[0], depth=self.depth, table=False, text=[])
        elif self.on and classes and (classes[0].startswith(self.EDGE) or "APPL" in classes[0]):
            self.done = True
        elif values.get("id") == self.anchor:
            self.on = True

    def handle_endtag(self, tag):
        if tag != "div" or self.done:
            return
        if self.skip:
            self.skip -= 1
        if self.block and self.depth == self.block["depth"]:
            if self.block["name"] not in HEADER or self.block["table"]:
                self.text += self.block["text"]
            self.block = None
        self.depth -= 1

    def handle_data(self, data):
        if self.skip or self.done:
            return
        if self.block:
            self.block["text"].append(data)
        elif self.on:
            self.text.append(data)


def letters(text):
    """Только буквы и цифры: пробелы и верхние индексы в двух способах различаются."""
    text = text.translate(str.maketrans("⁰¹²³⁴⁵⁶⁷⁸⁹", "0123456789"))
    return re.sub(r"[\W_]+", "", text).lower()


def article_text(db, unit_id):
    return "\n".join(row[0] for row in db.execute("SELECT text FROM unit_parts WHERE unit_id=? ORDER BY sequence", (unit_id,)))


def gaps(keys):
    whole = {int(key.split("^")[0]) for key in keys}
    return [number for number in range(1, max(whole, default=0) + 1) if number not in whole]


def content(page):
    return page[page.index('id="divCont"'):]


def lost_text(db, lex_id, lang, body):
    """Куски видимого текста страницы, которых нет в базе."""
    stored = letters("".join(f"{a} {b}" for a, b in db.execute(
        "SELECT number, heading FROM units WHERE lex_id=? AND lang=?", (lex_id, lang))) + "".join(row[0] for row in db.execute(
            "SELECT text FROM unit_parts p JOIN units u ON u.id=p.unit_id WHERE lex_id=? AND lang=?", (lex_id, lang))))
    lost = []
    for name, markup in ELEMENT.findall(body):
        if name == "CLAUSE_DEFAULT":  # слово «modda»/«Статья» хранится отдельно от номера
            markup = re.sub(r"^\s*(?:Стать[яи]?\s+)?\d+(?:\s*<sup\b.*?</sup>)?\s*(?:-\s*modda)?", "", plain(markup), flags=re.S | re.I)
            markup = re.sub(r"^[⁰¹²³⁴⁵⁶⁷⁸⁹]*\s*(?:-\s*modda)?", "", markup, flags=re.I)
        for piece in re.split(r"</?(?:td|th|tr|table|p|div|br|li|ul|ol)\b[^>]*>", markup):
            piece = letters(plain(piece))
            if piece and piece not in stored:
                lost.append((name, piece[:60]))
    return lost


def compare_copy(db, page, lex_id, lang, rng):
    """Сверяет со второй копией случайную статью, а если статей нет — весь документ."""
    rows = db.execute("SELECT id, number, heading, url FROM units WHERE lex_id=? AND lang=? AND kind='article' ORDER BY sequence",
                      (lex_id, lang)).fetchall()
    if rows:
        unit_id, number, heading, url = rng.choice(rows)
        reader = Visible(url.split("#")[1])
        ours = ("Статья " + number if lang == "ru" else number + "-modda") + heading + article_text(db, unit_id)
        where = f"{url} ст. {number}"
    else:
        reader = Visible(None)
        ours = "".join(heading + article_text(db, unit_id) for unit_id, heading in db.execute(
            "SELECT id, heading FROM units WHERE lex_id=? AND lang=? ORDER BY sequence", (lex_id, lang)).fetchall())
        where = f"{lex_id} {lang}, весь документ"
    reader.feed(content(page))
    live, ours = letters("".join(reader.text)), letters(ours)
    # В блоке «текст + таблица + текст» порядок кусков в базе другой, сам текст тот же.
    return where, len(ours), bool(ours) and (live == ours or not rows and Counter(live) == Counter(ours)), live, ours


def check(data=DATA, level=None, failed=(), seed=20261220, base=ROOT / "app/src/main/assets/law.db", lists=None, name="lexsim_full"):
    """Печатает подробности, возвращает словарь: errors, warnings, facts."""
    db, lists = sqlite3.connect(data / f"{name}.sqlite"), lists or LEVELS
    errors, warnings, total = [], [], Counter()
    levels = [level] if level else [row[0] for row in db.execute("SELECT DISTINCT level FROM acts ORDER BY level")]
    marks = ",".join("?" * len(levels))
    acts = db.execute(f"SELECT lex_id, title_uz, lang_missing FROM (SELECT lex_id, title_uz, level, ru_missing lang_missing FROM acts) "
                      f"WHERE level IN ({marks})", levels).fetchall()
    ids = {row[0] for row in acts}
    print("## Документы")
    broken = {lex_id: f"не скачан: {reason}" for lex_id, reason in failed}
    for lex_id, lang, detail in db.execute("SELECT lex_id, lang, detail FROM import_log WHERE event='не разобран'"):
        broken[lex_id] = f"не разобран ({lang}): {detail}"
    differ, ru_missing = [], []
    for lex_id, title, missing in acts:
        keys, editions, line = {}, {}, [f"{lex_id} {title[:60]}"]
        for lang, edition, file in db.execute("SELECT lang, edition, file FROM editions WHERE lex_id=?", (lex_id,)).fetchall():
            keys[lang] = [row[0] for row in db.execute(
                "SELECT key FROM units WHERE lex_id=? AND lang=? AND kind='article'", (lex_id, lang))]
            editions[lang] = edition
            parts, tables, pictures, size = db.execute(
                "SELECT count(*), coalesce(sum(p.kind='table'),0), coalesce(sum(pictures),0), coalesce(sum(length(text)),0) "
                "FROM unit_parts p JOIN units u ON u.id=p.unit_id WHERE u.lex_id=? AND u.lang=?", (lex_id, lang)).fetchone()
            body = content((data / file).read_text(encoding="utf-8"))
            lost = lost_text(db, lex_id, lang, body)
            total.update({f"статей {lang}": len(keys[lang]), "страниц": 1, "таблиц": tables, "рисунков": pictures})
            repeated = sorted(key for key, count in Counter(keys[lang]).items() if count > 1)
            line.append(f"{lang}: {len(keys[lang])} ст., частей {parts}, ред. {edition}, таблиц {tables}, рисунков {pictures}")
            for what, items in (("повторы", repeated), ("пропуски", gaps(keys[lang])), ("потеряно", lost)):
                if items:
                    line.append(f"   {lang} {what}: {len(items)} {items[:8]}")
            if lost:
                broken[lex_id] = f"потерян текст ({lang}): {lost[:2]}"
            if not size:
                # Скан без текста — не сбой, но отвечать по такому документу нельзя.
                (warnings.append(f"{lex_id} {lang}: текста нет, только рисунки ({pictures})") if pictures else
                 broken.setdefault(lex_id, f"нет текста ({lang})"))
        if missing:
            ru_missing.append(lex_id)
        if "ru" in keys and sorted(keys.get("uz", [])) != sorted(keys["ru"]):
            only = [sorted(set(a) - set(b))[:8] for a, b in ((keys.get("uz", []), keys["ru"]), (keys["ru"], keys.get("uz", [])))]
            differ.append(f"{lex_id}: статей uz {len(keys.get('uz', []))}, ru {len(keys['ru'])}; только uz {only[0]}, только ru {only[1]}")
            line.append("   РАСХОДЯТСЯ: " + differ[-1])
        if len({edition.split("_")[0] for edition in editions.values()}) > 1:
            total["разные даты редакций uz/ru"] += 1
        print("\n  ".join(line))
    warnings += differ

    listed = {row["lex_id"] for name in levels if (data / f"lists/{lists[name]}.json").exists()
              for row in json.loads((data / f"lists/{lists[name]}.json").read_text(encoding="utf-8"))["rows"]}
    waiting = {lex_id: why for lex_id, why in deferred().items() if lex_id in listed and lex_id not in ids}
    if waiting:
        total["отложено"] = len(waiting)
        warnings += [f"{lex_id}: отложен. {why}" for lex_id, why in waiting.items()]
    expected = len(listed) - len(waiting)
    if len(acts) + len(broken.keys() - ids) < expected:
        errors.append(f"в базе {len(acts)} документов, в списке {expected}")
    if len(broken) > max(len(ids) * SHARE, 0 if level == "A" else 1):  # кодексы нужны все, среди законов один может не открыться
        errors.append(f"плохих документов {len(broken)} из {expected}")
    warnings += [f"{lex_id}: {why}" for lex_id, why in broken.items()]
    for problem in db.execute("PRAGMA integrity_check"):
        if problem[0] != "ok":
            errors.append(f"SQLite: {problem[0]}")
    if db.execute("PRAGMA foreign_key_check").fetchone():
        errors.append("SQLite: нарушены внешние ключи")

    leaked = [(uid, text[:120]) for lex_id, uid, text in db.execute(
        "SELECT u.lex_id, uid, p.text FROM unit_parts p JOIN units u ON u.id=p.unit_id WHERE p.kind<>'table'")
        if lex_id in ids and NOTE_LIKE.search(text)]
    print(f"\n## Похожи на пометки, но лежат в тексте: {len(leaked)}")
    for item in leaked[:30]:
        print("  ", item)
    total["похожи на пометки в тексте"] = len(leaked)
    for what, table, where in (("пометок", "amendment_notes", ""), ("ru_unofficial статей", "units", " AND ru_unofficial=1 AND kind='article'"),
                               ("ru_unofficial актов", "acts", " AND ru_unofficial=1"), ("hidden", "acts", " AND hidden=1")):
        total[what] = db.execute(f"SELECT count(*) FROM {table} WHERE lex_id IN (SELECT lex_id FROM acts WHERE level IN ({marks})){where}",
                                 levels).fetchone()[0]

    for lex_id, key in DEMO:
        for lang in ("uz", "ru") if lex_id in ids else ():
            if not db.execute("SELECT 1 FROM units WHERE lex_id=? AND lang=? AND kind='article' AND key=?", (lex_id, lang, key)).fetchone():
                errors.append(f"нет демо-статьи {key} в {lex_id} {lang}")

    print("\n## Сверка со второй копией страницы")
    rng, same, compared = random.Random(seed), 0, 0
    for name in levels:
        for file in sorted((data / "check" / lists[name]).glob("*.html")):
            lex_id, lang = file.stem.rsplit("_", 1)
            page = file.read_text(encoding="utf-8")
            row = db.execute("SELECT edition FROM editions WHERE lex_id=? AND lang=?", (int(lex_id), lang)).fetchone()
            if not row:
                continue
            if row[0] != edition_of(page):
                warnings.append(f"{lex_id} {lang}: за время загрузки вышла новая редакция {edition_of(page)}")
                continue
            where, size, equal, live, ours = compare_copy(db, page, int(lex_id), lang, rng)
            compared += 1
            same += equal
            print(f"   {'совпала' if equal else 'НЕ СОВПАЛА'}: {where}, {size} знаков")
            if not equal:
                errors.append(f"не совпала сверка: {where}")
                print("      сайт:", live[:200], "\n      база:", ours[:200])
    total["сверка: совпало"], total["сверка: всего"] = same, compared
    if not compared:
        errors.append("нет копий для сверки")

    if base.exists():
        print("\n## Прежняя база")
        old = sqlite3.connect(f"{base.as_uri()}?mode=ro", uri=True)
        for lex_id in sorted(ids):
            before = {re.sub(r"_\d+$", "", uid.split(":m")[1]): body for uid, body in old.execute(
                "SELECT uid, body FROM articles JOIN acts ON acts.id=act WHERE lex=?", (str(lex_id),)) if ":m" in uid}
            if not before:
                continue
            now = {key: article_text(db, unit_id) for key, unit_id in db.execute(
                "SELECT key, id FROM units WHERE lex_id=? AND lang='uz' AND kind='article'", (lex_id,))}
            changed = sorted(key for key in before.keys() & now.keys() if letters(before[key]) != letters(now[key]))
            gone = sorted(before.keys() - now.keys())
            total["актов в прежней базе"] += 1
            print(f"   {lex_id}: было {len(before)}, стало {len(now)}, нет в новой {gone[:8]}, текст другой {changed[:8]}")
            if gone or changed:
                warnings.append(f"{lex_id}: с прежней базой расходятся статьи {(gone + changed)[:8]}")
        old.close()
    db.close()
    total["актов"], total["актов без русского"] = len(acts), len(ru_missing)
    print("\n## Ошибки:", len(errors), "Замечания:", len(warnings))
    for item in errors:
        print("  ОШИБКА", item)
    for item in warnings:
        print("  -", item)
    return dict(errors=errors, warnings=warnings, facts=dict(total))


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", type=Path, default=DATA)
    parser.add_argument("--level", choices="ABCD")
    parser.add_argument("--seed", type=int, default=20261220)
    parser.add_argument("--demo", action="store_true", help="проверить lexsim_demo.sqlite")
    args = parser.parse_args()
    raise SystemExit(1 if check(args.data, args.level, seed=args.seed, **(dict(lists=DEMO_LISTS, name="lexsim_demo") if args.demo else {}))["errors"] else 0)
