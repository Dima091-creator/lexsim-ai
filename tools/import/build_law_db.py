"""Собирает базу законов для приложения: app/src/main/assets/law.db.

Запуск из корня проекта: python -I -X utf8 tools/import/build_law_db.py
Исходники только читаются. Повторный запуск даёт тот же результат.

1. Берёт базу LexSim: 2.4 (LexSim-UZ-2.3.sqlite), если файл есть, иначе стартовую 2.2.
2. Оставляет действующие акты и статьи, прячет законы о поправках и ратификации.
3. Убирает из текста статей пометки о поправках, исправляет номера кодексов.
4. Добавляет законы, сохранённые с lex.uz (папка reference/lexuz-2026-12-20).
5. Строит поисковый индекс по основам слов.
"""
import html
import json
import re
import sqlite3
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from textnorm import stems  # noqa: E402

ROOT = HERE.parents[1]
REFERENCE = ROOT / "reference"
SOURCES_24 = [REFERENCE / "lexsim-2.4-src/LexSim-UZ-2.3.sqlite",
              REFERENCE / "lexsim-2.4-src/app/src/main/assets/lexsim/LexSim-UZ-2.3.sqlite"]
SOURCE_22 = REFERENCE / "friend-apk/unpacked/assets/lexsim/LexSim-UZ-starter.sqlite"
CONSTITUTION = REFERENCE / "lexsim-2.4-src/app/src/main/assets/constitution.json"
LEXUZ = REFERENCE / "lexuz-2026-12-20"
TARGET = ROOT / "app/src/main/assets/law.db"

# Пометка занимает отдельный абзац: «(161-moddaning ikkinchi qismi … Qonuni tahririda — …)».
NOTE = re.compile(r"^\(.*(?:asosan|muvofiq|tahriri|bilan (?:chiqarilgan|toʻldirilgan)|QHT|milliy bazasi|Axborotnoma|toʻplami).*\)\w?\.?\s*$")
GONE = re.compile(r"chiqarib tashlangan|chiqarilgan|oʻz kuchini yoʻqotgan")
OLD_EDITION = re.compile(r"^(Oldingi tahrirga qarang\.?|LexUZ sharhi.*)$")
APPROVED = re.compile(r"((?:\d{4}-yil \d+-\w+da qabul qilingan [\w‘ʻ’-]+-sonli(?: va )?)+) ?[Qq]onun(?:i|lari) bilan "
                      r"tasdiqlangan Oʻzbekiston Respublikasi(?:ning)? ([^()]{3,60}?kodeksi)")


def clean_body(body):
    """Возвращает текст без пометок и признак, что статья отменена целиком."""
    kept, removed = [], []
    for line in body.replace("\xa0", " ").split("\n"):
        line = line.strip()
        if not line or OLD_EDITION.match(line):
            continue
        (removed if NOTE.match(line) else kept).append(line)
    return "\n".join(kept), not kept and any(GONE.search(n) for n in removed), len(removed)


def approval_numbers(source):
    """Номера законов, утвердивших кодексы. Берутся только из текста самой базы."""
    found = {}
    for (body,) in source.execute("SELECT body FROM units"):
        for match in APPROVED.finditer(body):
            numbers = re.findall(r"qilingan ([\w‘ʻ’-]+?)-sonli", match[1])
            found[match[2]] = [n.replace("OʻRQ", "O‘RQ") for n in numbers]
    return found


def chapter_names(source, document):
    units = {row[0]: row[1:] for row in source.execute(
        "SELECT id, parent_id, kind, heading FROM units WHERE document_id=?", (document,))}

    def chapter(unit):
        while unit in units:
            parent, kind, heading = units[unit]
            if kind in ("bob", "bolim"):
                return heading
            unit = parent
        return ""
    return lambda unit: chapter(units[unit][0])


def read_lexsim(source, keep_laws):
    approvals = approval_numbers(source)
    documents = source.execute("SELECT id, lex_id, title, number, form, adopted_date, effective_date, url "
                               "FROM documents WHERE status='amalda'").fetchall()
    for document, lex, title, number, form, adopted, effective, url in documents:
        if form == "Qonun" and lex not in keep_laws:
            continue
        if form not in ("Qonun", "Kodeks", "Konstitutsiya"):
            continue
        approved = ""
        if form != "Qonun":
            number = ""
            numbers = approvals.get(re.sub(r" \((birinchi|ikkinchi) qism\)", "",
                                           title.replace("Oʻzbekiston Respublikasining ", "")), [])
            if len(numbers) > 1:
                numbers = [numbers[1 if "ikkinchi" in title else 0]]
            approved = numbers[0] if numbers else ""
        chapter = chapter_names(source, document)
        articles = [dict(uid=uid, number=shown or key or "", heading=heading, body=body, url=link, chapter=chapter(unit))
                    for unit, uid, key, shown, heading, body, link in source.execute(
                        "SELECT id, uid, number, number_display, heading, body, url FROM units "
                        "WHERE document_id=? AND kind='modda' AND is_current=1 ORDER BY sequence", (document,))]
        yield dict(lex=lex, title=title, kind=form, number=number or "", approved=approved, adopted=adopted,
                   effective=effective, url=url, articles=articles)


ELEMENT = re.compile(r'<div class="([A-Z_]+) lx_elem"[^>]*>.*?<div name="(-?\d+)" id="\2">(.*?)</div></div>', re.S)


def plain(markup):
    markup = re.sub(r"<sup>\s*(\d+)\s*</sup>", lambda m: m[1].translate(str.maketrans("0123456789", "⁰¹²³⁴⁵⁶⁷⁸⁹")), markup)
    markup = re.sub(r"<br\s*/?>", "\n", markup)
    text = html.unescape(re.sub(r"<[^>]+>", "", markup)).replace("\xa0", " ")
    return re.sub(r"[ \t]+", " ", text).strip()


def read_lexuz(lex, meta):
    page = (LEXUZ / meta["file"]).read_text(encoding="utf-8")
    page = page[page.index('id="divCont"'):]
    # Пометки лежат в отдельных блоках COMMENT и CHANGES_ORIGINS, в текст они не попадают.
    title, chapter, article, articles = "", "", None, []
    url = f"https://lex.uz/uz/docs/{lex}"
    for kind, anchor, markup in ELEMENT.findall(page):
        text = plain(markup)
        if kind == "ACT_TITLE":
            title = text
        elif kind == "TEXT_HEADER_DEFAULT":
            chapter = text
        elif kind == "CLAUSE_DEFAULT":
            number = re.match(r"(\d+)([⁰¹²³⁴⁵⁶⁷⁸⁹]*)\s*-modda", text)
            if not number:
                raise SystemExit(f"{lex}: непонятный заголовок статьи: {text}")
            key = number[1] + ("^" + number[2].translate(str.maketrans("⁰¹²³⁴⁵⁶⁷⁸⁹", "0123456789")) if number[2] else "")
            article = dict(uid=f"lex:{lex}:m{key}", number=number[1] + number[2], heading=text, body="",
                           url=f"{url}#{anchor}", chapter=chapter)
            articles.append(article)
        elif kind in ("ACT_TEXT", "TABLE_STD") and article and text:
            article["body"] += text + "\n"
        elif kind == "SIGNATURE":
            break
    return dict(lex=lex, title=title, kind="Qonun", number=meta["number"], approved="", adopted=meta["adopted"],
                effective=meta["effective"], url=url, articles=articles)


def main():
    config = json.loads((HERE / "acts.json").read_text(encoding="utf-8"))
    hints = json.loads((HERE / "hints.json").read_text(encoding="utf-8"))
    path = next((p for p in SOURCES_24 if p.exists()), SOURCE_22)
    source = sqlite3.connect(f"{path.as_uri()}?mode=ro", uri=True)
    keywords = {}
    if CONSTITUTION.exists():
        for item in json.loads(CONSTITUTION.read_text(encoding="utf-8"))["articles"]:
            words = item.get("keywords") or ""
            keywords[item["uid"]] = " ".join([item.get("topic") or "", words if isinstance(words, str) else " ".join(words)])
    for uid, words in hints["keywords"].items():
        keywords[uid] = keywords.get(uid, "") + " " + words

    acts = list(read_lexsim(source, set(config["keep_laws"])))
    present = {act["lex"] for act in acts}
    acts += [read_lexuz(lex, meta) for lex, meta in config["lexuz"].items() if lex not in present]
    order = {lex: place for place, lex in enumerate(config["acts"])}
    unknown = [act["lex"] for act in acts if act["lex"] not in order]
    if unknown and path == SOURCE_22:
        raise SystemExit(f"Нет русского названия в acts.json: {unknown}")
    acts.sort(key=lambda act: order.get(act["lex"], 999))

    TARGET.parent.mkdir(parents=True, exist_ok=True)
    TARGET.unlink(missing_ok=True)
    target = sqlite3.connect(TARGET)
    target.executescript("""
        PRAGMA page_size=4096;
        CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT NOT NULL) WITHOUT ROWID;
        CREATE TABLE acts(id INTEGER PRIMARY KEY, lex TEXT NOT NULL UNIQUE, kind TEXT NOT NULL, number TEXT NOT NULL,
            approved_by TEXT NOT NULL, adopted TEXT NOT NULL, effective TEXT NOT NULL, title TEXT NOT NULL,
            title_ru TEXT NOT NULL, short TEXT NOT NULL, short_ru TEXT NOT NULL, url TEXT NOT NULL, articles INTEGER NOT NULL);
        CREATE TABLE articles(id INTEGER PRIMARY KEY, uid TEXT NOT NULL UNIQUE, act INTEGER NOT NULL REFERENCES acts(id),
            number TEXT NOT NULL, heading TEXT NOT NULL, chapter TEXT NOT NULL, body TEXT NOT NULL, url TEXT NOT NULL);
        CREATE INDEX articles_act ON articles(act, id);
        CREATE VIRTUAL TABLE search USING fts4(content="", head, body, words);
        CREATE TABLE hints(pattern TEXT NOT NULL, uids TEXT NOT NULL);
        CREATE TABLE dictionary(ru TEXT NOT NULL, uz TEXT NOT NULL);
        CREATE TABLE summaries(uid TEXT PRIMARY KEY REFERENCES articles(uid), uz TEXT NOT NULL, ru TEXT NOT NULL);
    """)
    notes = repealed = number = 0
    for place, act in enumerate(acts, 1):
        short, short_ru, title_ru = config["acts"].get(act["lex"], [act["title"]] * 3)
        rows = []
        for article in act["articles"]:
            body, gone, removed = clean_body(article["body"])
            notes += removed
            if gone or not body:
                repealed += 1
                continue
            rows.append((article, body))
        target.execute("INSERT INTO acts VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)", (
            place, act["lex"], act["kind"], act["number"], act["approved"], act["adopted"] or "", act["effective"] or "",
            act["title"], title_ru, short, short_ru, act["url"], len(rows)))
        for article, body in rows:
            number += 1
            heading = re.sub(r"^\S+\s*-modda\s*\.?\s*", "", article["heading"]).strip()
            target.execute("INSERT INTO articles VALUES(?,?,?,?,?,?,?,?)", (
                number, article["uid"], place, article["number"], heading, article["chapter"], body, article["url"]))
            target.execute("INSERT INTO search(docid, head, body, words) VALUES(?,?,?,?)", (
                number, " ".join(stems(heading)), " ".join(stems(body)),
                " ".join(stems(" ".join([keywords.get(article["uid"], ""), article["chapter"], short])))))
    known = {uid for (uid,) in target.execute("SELECT uid FROM articles")}
    for uid, summary in config.get("summaries", {}).items():
        if uid not in known:
            raise SystemExit(f"Нет источника для краткого ответа: {uid}")
        target.execute("INSERT INTO summaries VALUES(?,?,?)", (uid, summary["uz"], summary["ru"]))
    for rule in hints["rules"]:
        missing = [uid for uid in rule["uids"] if uid not in known]
        if missing:
            raise SystemExit(f"Подсказка ссылается на статью, которой нет: {missing}")
        re.compile(rule["pattern"])
        target.execute("INSERT INTO hints VALUES(?,?)", (rule["pattern"], " ".join(rule["uids"])))
    target.executemany("INSERT INTO dictionary VALUES(?,?)", hints["dictionary"].items())
    target.execute("INSERT INTO meta VALUES('source', ?)", (path.name,))
    target.execute("INSERT INTO meta VALUES('checked', '2026-12-20')")
    target.execute("INSERT INTO search(search) VALUES('optimize')")
    target.commit()
    target.execute("VACUUM")
    target.close()

    print(f"Источник: {path.name}")
    print(f"Актов: {len(acts)}, статей: {number}, убрано пометок: {notes}, пропущено отменённых и пустых статей: {repealed}")
    for act in acts:
        print(f"  {act['lex']:>9} {act['kind']:<13} {act['number'] or act['approved'] or '—':<9} {config['acts'].get(act['lex'], [''])[0]}")
    print(f"Размер: {TARGET.stat().st_size / 1e6:.1f} МБ")


if __name__ == "__main__":
    main()
