"""Собирает data/lexdb/lexsim_full.sqlite из кэша страниц. Сеть не нужна.

    python -X utf8 tools/lexcrawl/build.py
"""
import argparse
import datetime
import hashlib
import json
import re
import sqlite3
from pathlib import Path

from net import DATA, HERE, ROOT
from parse import parse

SCHEMA = """
CREATE TABLE acts(
  lex_id INTEGER PRIMARY KEY, ru_lex_id INTEGER, kind TEXT NOT NULL, number TEXT NOT NULL, approved_by TEXT NOT NULL,
  approved_source TEXT NOT NULL, title_uz TEXT NOT NULL, title_ru TEXT NOT NULL, requisites TEXT NOT NULL,
  adopted TEXT NOT NULL, effective TEXT NOT NULL, status TEXT NOT NULL, status_checked TEXT NOT NULL,
  level TEXT NOT NULL, hidden INTEGER NOT NULL, ru_missing INTEGER NOT NULL, ru_unofficial INTEGER NOT NULL, url_uz TEXT NOT NULL, url_ru TEXT NOT NULL);
CREATE TABLE editions(
  id INTEGER PRIMARY KEY, lex_id INTEGER NOT NULL REFERENCES acts(lex_id), lang TEXT NOT NULL, edition TEXT NOT NULL,
  text_sha256 TEXT NOT NULL, html_sha256 TEXT NOT NULL, fetched TEXT NOT NULL, translit INTEGER NOT NULL,
  file TEXT NOT NULL, UNIQUE(lex_id, lang));
CREATE TABLE units(
  id INTEGER PRIMARY KEY, uid TEXT NOT NULL UNIQUE, lex_id INTEGER NOT NULL REFERENCES acts(lex_id), lang TEXT NOT NULL,
  parent_id INTEGER REFERENCES units(id), kind TEXT NOT NULL, key TEXT NOT NULL, number TEXT NOT NULL,
  heading TEXT NOT NULL, sequence INTEGER NOT NULL, url TEXT NOT NULL, ru_unofficial INTEGER NOT NULL);
CREATE TABLE unit_parts(
  id INTEGER PRIMARY KEY, unit_id INTEGER NOT NULL REFERENCES units(id), sequence INTEGER NOT NULL, kind TEXT NOT NULL,
  number TEXT NOT NULL, text TEXT NOT NULL, table_json TEXT, pictures INTEGER NOT NULL, anchor INTEGER);
CREATE TABLE amendment_notes(
  id INTEGER PRIMARY KEY, lex_id INTEGER NOT NULL REFERENCES acts(lex_id), lang TEXT NOT NULL,
  unit_id INTEGER REFERENCES units(id), after_part INTEGER NOT NULL, kind TEXT NOT NULL, text TEXT NOT NULL);
CREATE TABLE links(
  id INTEGER PRIMARY KEY, lex_id INTEGER NOT NULL REFERENCES acts(lex_id), lang TEXT NOT NULL,
  unit_id INTEGER REFERENCES units(id), part_id INTEGER, note_id INTEGER, target_page_id INTEGER NOT NULL,
  target_lex_id INTEGER, target_anchor INTEGER, target_unit_id INTEGER, text TEXT NOT NULL, inside INTEGER NOT NULL);
CREATE TABLE topics(
  topic TEXT NOT NULL, lex_id INTEGER NOT NULL REFERENCES acts(lex_id), unit_id INTEGER REFERENCES units(id),
  auto INTEGER NOT NULL, rule TEXT NOT NULL);
CREATE TABLE import_log(
  id INTEGER PRIMARY KEY, at TEXT NOT NULL, lex_id INTEGER, lang TEXT, source TEXT NOT NULL, event TEXT NOT NULL,
  amount INTEGER, detail TEXT NOT NULL);
CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT NOT NULL);
INSERT INTO meta VALUES('quote_lang','uz');
CREATE INDEX acts_ru ON acts(ru_lex_id);
CREATE INDEX units_act ON units(lex_id, lang, kind, key);
CREATE INDEX parts_unit ON unit_parts(unit_id, sequence);
CREATE INDEX notes_unit ON amendment_notes(unit_id);
CREATE VIRTUAL TABLE fts USING fts5(heading, body, lang UNINDEXED, content='', tokenize='unicode61');
"""
KINDS = {4131: "Konstitutsiya", 3964: "Kodeks", 3968: "Qonun"}
KIND_WORDS = [("plenum", "Plenum qarori"), ("farmoyish", "Farmoyish"), ("farmon", "Farmon"), ("qaror", "Qaror"), ("qonun", "Qonun")]
LEVELS = {"A": "A", "B": "B", "C": "C", "D": "D"}  # уровень: файл списка
DEMO = {"A": "A", "B": "B_demo", "C": "C_demo"}
APOSTROPHES = re.compile("['‘’ʻʼ`´′]")


def search_form(text):
    """Апострофы пишут по-разному (oʻ, o‘, o'), поэтому в поиске их нет."""
    return APOSTROPHES.sub("", text).lower().replace("ё", "е")


def approvals(base):
    """Номера законов, утвердивших кодексы: на страницах кодексов их нет, берём из прежней базы."""
    if not base.exists():
        return {}
    connection = sqlite3.connect(f"{base.as_uri()}?mode=ro", uri=True)
    found = {int(lex): number for lex, number in
             connection.execute("SELECT lex, approved_by FROM acts WHERE approved_by<>''")}
    connection.close()
    return found


def kind_of(row):
    words = row["requisites"].lower().split(",")[0]
    return KINDS.get(row.get("form_id")) or next((kind for word, kind in KIND_WORDS if word in words), "")


def unit_uid(lex_id, lang, unit, used):
    name = f"m{unit['key']}" if unit["kind"] == "article" else f"{unit['kind']}{unit['order']}"
    uid = f"lex:{lex_id}:{name}" + ("" if lang == "uz" else f":{lang}")
    if uid in used:
        uid += f"~{unit['order']}"
    used.add(uid)
    return uid


def add_document(db, entry, act, parsed, topics):
    lex_id, lang = entry["lex_id"], parsed["lang"]
    texts = [unit["number"] + " " + unit["heading"] + "\n" + "\n".join(part["text"] for part in unit["parts"])
             for unit in parsed["units"]]
    db.execute("INSERT INTO editions(lex_id,lang,edition,text_sha256,html_sha256,fetched,translit,file) VALUES(?,?,?,?,?,?,0,?)",
               (lex_id, lang, entry["edition"], hashlib.sha256("\n".join(texts).encode()).hexdigest(),
                entry["html_sha256"], entry["fetched"], entry["file"]))
    ids, used = {}, set()

    def add_links(items, unit_id, part_id=None, note_id=None):
        db.executemany("INSERT INTO links(lex_id,lang,unit_id,part_id,note_id,target_page_id,target_anchor,text,inside) "
                       "VALUES(?,?,?,?,?,?,?,?,0)",
                       [(lex_id, lang, unit_id, part_id, note_id, link["target"], link["anchor"], link["text"])
                        for link in items])

    for unit in parsed["units"]:
        unit_id = db.execute(
            "INSERT INTO units(uid,lex_id,lang,parent_id,kind,key,number,heading,sequence,url,ru_unofficial) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
            (unit_uid(lex_id, lang, unit, used), lex_id, lang, ids.get(unit["parent"]), unit["kind"], unit["key"],
             unit["number"], unit["heading"], unit["order"], f"{entry['url']}#{unit['anchor']}",
             int(unit["order"] in parsed["unofficial"]))).lastrowid
        ids[unit["order"]] = unit_id
        for sequence, part in enumerate(unit["parts"], 1):
            part_id = db.execute(
                "INSERT INTO unit_parts(unit_id,sequence,kind,number,text,table_json,pictures,anchor) VALUES(?,?,?,?,?,?,?,?)",
                (unit_id, sequence, part["kind"], part["number"], part["text"],
                 json.dumps(part["rows"], ensure_ascii=False) if part["rows"] else None, part["pictures"],
                 part["anchor"])).lastrowid
            add_links(part["links"], unit_id, part_id=part_id)
        body = "\n".join(part["text"] for part in unit["parts"])
        db.execute("INSERT INTO fts(rowid,heading,body,lang) VALUES(?,?,?,?)",
                   (unit_id, search_form(unit["heading"]), search_form(body), lang))
        if unit["kind"] == "article":
            sample = (unit["heading"] + " " + body).lower()
            for topic, words in topics["words"].items():
                word = next((word for word in words if word in unit["heading"].lower() or sample.count(word) >= 3), None)
                if word:
                    db.execute("INSERT INTO topics VALUES(?,?,?,1,?)", (topic, lex_id, unit_id, f"слово: {word}"))
    for note in parsed["notes"]:
        note_id = db.execute(
            "INSERT INTO amendment_notes(lex_id,lang,unit_id,after_part,kind,text) VALUES(?,?,?,?,?,?)",
            (lex_id, lang, ids.get(note["unit"]), note["after_part"], note["kind"], note["text"])).lastrowid
        add_links(note["links"], ids.get(note["unit"]), note_id=note_id)
    db.execute("INSERT INTO import_log(at,lex_id,lang,source,event,amount,detail) VALUES(?,?,?,?,?,?,?)",
               (entry["fetched"], lex_id, lang, entry["url"], "загружено", entry["bytes"], f"редакция {entry['edition']}"))


def build(data=DATA, lists=None, name="lexsim_full", base=ROOT / "app/src/main/assets/law.db"):
    rows = {}
    for level, file in (lists or LEVELS).items():
        path = data / f"lists/{file}.json"
        if path.exists():
            listing = json.loads(path.read_text(encoding="utf-8"))
            for row in listing["rows"]:
                rows.setdefault(row["lex_id"], dict(row, level=level, checked=listing["checked"]))
    tree_file = data / "lists/D/tree.json"
    tree = json.loads(tree_file.read_text(encoding="utf-8")) if tree_file.exists() else {}
    entries = {}
    for line in (data / "manifest.jsonl").read_text(encoding="utf-8").splitlines():
        entry = json.loads(line)
        entries.setdefault(entry["lex_id"], {})[entry["lang"]] = entry
    topics = json.loads((HERE / "topics.json").read_text(encoding="utf-8"))
    approved = approvals(base)
    target, temp = data / f"{name}.sqlite", data / f"{name}.part"
    temp.unlink(missing_ok=True)
    db = sqlite3.connect(temp)
    db.executescript(SCHEMA)
    for lex_id, versions in entries.items():
        if lex_id not in rows or not versions.get("uz", {}).get("file"):
            continue
        row, uz, ru = rows[lex_id], versions["uz"], versions.get("ru", {})
        pages = {}
        for lang, entry in (("uz", uz), ("ru", ru)):
            if entry.get("file"):
                try:
                    pages[lang] = parse((data / entry["file"]).read_text(encoding="utf-8"), lang)
                except Exception as error:  # один сложный документ не должен срывать сборку, check.py его покажет
                    db.execute("INSERT INTO import_log(at,lex_id,lang,source,event,detail) VALUES(?,?,?,?,'не разобран',?)",
                               (entry["fetched"], lex_id, lang, entry["url"], repr(error)))
        if "uz" not in pages:
            continue
        number = re.search(r"yildagi (\S+?)-son", row["requisites"])
        db.execute("INSERT INTO acts VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", (
            lex_id, ru.get("page_id"), kind_of(row), number[1] if number else "",
            approved.get(lex_id, ""), "law.db" if lex_id in approved else "", row["title"],
            pages["ru"]["title"] if "ru" in pages else "", row["requisites"], pages["uz"]["adopted"],
            pages["uz"]["effective"], "действует" if row["status"] == "Y" else row["status"], row["checked"], row["level"],
            int(bool(row.get("hidden"))), int("ru" not in pages), int(bool("ru" in pages and pages["ru"]["unofficial"])), uz["url"], ru.get("url", "") if "ru" in pages else ""))
        for topic in topics["acts"].get(str(lex_id), []):
            db.execute("INSERT INTO topics VALUES(?,?,NULL,1,'акт')", (topic, lex_id))
        for node in dict.fromkeys(pages["uz"]["okoz"]):
            if node in tree:
                db.execute("INSERT INTO topics VALUES(?,?,NULL,1,?)", (tree[node][1], lex_id, f"okoz:{node}"))
        for lang, parsed in pages.items():
            add_document(db, versions[lang], row, parsed, topics)
        if "ru" not in pages:
            db.execute("INSERT INTO import_log(at,lex_id,lang,source,event,detail) VALUES(?,?,'ru',?,'ru_missing','')",
                       (ru.get("fetched", ""), lex_id, uz["url"]))
    # Ссылка ведёт внутрь базы, если её документ загружен. Узбекские адреса бывают без минуса.
    db.execute("""UPDATE links SET target_lex_id=(SELECT lex_id FROM acts WHERE acts.lex_id=-abs(target_page_id)
                  OR acts.ru_lex_id=abs(target_page_id))""")
    db.execute("UPDATE links SET inside=1 WHERE target_lex_id IS NOT NULL")
    db.execute("CREATE TEMP TABLE places AS SELECT u.id unit_id, u.lex_id, u.lang, "
               "CAST(substr(u.url, instr(u.url,'#')+1) AS INTEGER) anchor FROM units u "
               "UNION ALL SELECT u.id, u.lex_id, u.lang, p.anchor FROM unit_parts p JOIN units u ON u.id=p.unit_id")
    db.execute("CREATE INDEX temp.places_at ON places(lex_id, lang, anchor)")
    db.execute("""UPDATE links SET target_unit_id=(SELECT unit_id FROM places p WHERE p.lex_id=links.target_lex_id
                  AND p.lang=links.lang AND p.anchor=links.target_anchor LIMIT 1) WHERE inside=1""")
    db.execute("INSERT INTO import_log(at,source,event,amount,detail) VALUES(?,?,?,?,'')",
               (datetime.datetime.now().astimezone().isoformat(timespec="seconds"), "build.py", "база собрана", len(entries)))
    db.commit()
    db.execute("VACUUM")
    db.close()
    temp.replace(target)
    return target


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", type=Path, default=DATA)
    parser.add_argument("--demo", action="store_true", help="демо-набор: lexsim_demo.sqlite")
    args = parser.parse_args()
    path = build(args.data, DEMO, "lexsim_demo") if args.demo else build(args.data)
    print(path, f"{path.stat().st_size / 1e6:.1f} МБ")
