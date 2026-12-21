"""Готовит из демо-набора базу в формате приложения: data/lexdb/app/law_new.db. Приложение не меняет.

    python -X utf8 tools/lexcrawl/to_app.py

Берёт узбекские статьи кодексов и законов. Постановления Пленума не берёт: у них нет статей,
а приложение подписывает каждый источник словами «Статья N».
"""
import datetime
import json
import re
import sqlite3
import sys
from pathlib import Path

from net import DATA, HERE, ROOT, Stop

IMPORT = HERE.parent / "import"
sys.path.insert(0, str(IMPORT))
from textnorm import stems  # noqa: E402

OLD = ROOT / "app/src/main/assets/law.db"
APP = DATA / "app"
UID = re.compile(r"lex:-\d+:m\d+(?:\^\d+)?(?:_\d+)?")
NAMES = re.compile(r"[‘’ʻʼ]")


def read_only(path):
    return sqlite3.connect(f"{path.resolve().as_uri()}?mode=ro", uri=True)


def current(uid):
    """В прежней базе у некоторых статей ключ с хвостом «_2», в новой хвоста нет."""
    return re.sub(r"_\d+$", "", uid)


def used_by_app():
    """Статьи, на которые ссылаются экраны приложения, его тесты и контрольные вопросы."""
    found = {}
    places = [*(ROOT / "app/src").rglob("*.kt"), *(ROOT / "tests/eval").glob("*.csv")]
    for path in places:
        for uid in UID.findall(path.read_text(encoding="utf-8")):
            # Журналы прежних прогонов хранят старые ключи, в коде приложения ключ должен совпасть точно.
            found.setdefault(uid if path.suffix == ".kt" else current(uid), path.name)
    found.pop("lex:-1:m1", None)  # выдуманный пример в тесте
    return found


def short_names(act, config, names):
    """Короткие имена и русское полное имя. Для прежних актов остаются имена из приложения."""
    if act["lex_id"] in names and names[act["lex_id"]][0]:  # новая редакция: на сайте она названа законом об изменениях
        title, russian = names[act["lex_id"]]
        return [title, russian, f"Закон «{russian}»"]
    known = config["acts"].get(str(act["lex_id"]))
    if known:
        return known
    short = re.sub(r"^[“«\"]|[”»\"]$", "", act["title_uz"])
    russian = names.get(act["lex_id"], ("", ""))[1] or act["title_ru"] or act["title_uz"]
    return [short, russian, act["title_ru"] or russian]


def export(source, target, old=OLD, names=None, strict=True):
    """Возвращает словарь с итогами. strict=False нужен для пробы на неполном наборе."""
    config = json.loads((IMPORT / "acts.json").read_text(encoding="utf-8"))
    hints = json.loads((IMPORT / "hints.json").read_text(encoding="utf-8"))
    base, before = read_only(source), read_only(old)
    base.row_factory = sqlite3.Row
    keywords = {current(uid): words for uid, words in hints["keywords"].items()}
    order = {int(lex): place for place, lex in enumerate(config["acts"])}
    acts = [dict(row) for row in base.execute("SELECT rowid,* FROM acts WHERE level IN ('A','B') AND hidden=0")]
    today = datetime.date.today().isoformat()
    not_in_force = [act["title_uz"] for act in acts if act["effective"] > today]
    acts = [act for act in acts if act["effective"] <= today]
    acts.sort(key=lambda act: (order.get(act["lex_id"], 999), act["level"], act["title_uz"]))

    target.parent.mkdir(parents=True, exist_ok=True)
    part = target.with_suffix(".part")
    part.unlink(missing_ok=True)
    db = sqlite3.connect(part)
    db.execute("PRAGMA page_size=4096")
    # Схема берётся из самой базы приложения, чтобы они не разошлись.
    for (statement,) in before.execute("SELECT sql FROM sqlite_master WHERE sql IS NOT NULL AND name NOT LIKE 'search\\_%' ESCAPE '\\' "
                                       "ORDER BY type='index'"):
        db.execute(statement)
    number = 0
    without_articles = []
    for act in acts:
        rows = []
        for unit in base.execute("SELECT u.id,u.uid,u.number,u.heading,u.url,u.parent_id FROM units u WHERE u.lex_id=? AND u.lang='uz' "
                                 "AND u.kind='article' ORDER BY u.sequence", (act["lex_id"],)):
            body = "\n".join(text for (text,) in base.execute(
                "SELECT text FROM unit_parts WHERE unit_id=? ORDER BY sequence", (unit["id"],)) if text)
            if body:
                rows.append((unit, body))
        if not rows:
            without_articles.append(act["title_uz"])
            continue
        place = db.execute("SELECT count(*)+1 FROM acts").fetchone()[0]
        short, short_ru, title_ru = short_names(act, config, names or {})
        act_number = NAMES.sub("‘", act["number"]) if act["kind"] == "Qonun" else ""
        db.execute("INSERT INTO acts(id,lex,kind,number,approved_by,adopted,effective,title,title_ru,short,short_ru,url,articles) "
                   "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
                   (place, str(act["lex_id"]), act["kind"], act_number, act["approved_by"], act["adopted"], act["effective"],
                    short if (names or {}).get(act["lex_id"], ("",))[0] else act["title_uz"], title_ru, short, short_ru, act["url_uz"], len(rows)))
        chapters = {}
        for unit, body in rows:
            parent = unit["parent_id"]
            if parent not in chapters:
                chapters[parent] = chapter(base, parent)
            number += 1
            db.execute("INSERT INTO articles(id,uid,act,number,heading,chapter,body,url) VALUES(?,?,?,?,?,?,?,?)",
                       (number, unit["uid"], place, unit["number"], unit["heading"], chapters[parent], body, unit["url"]))
            words = " ".join([keywords.get(unit["uid"], ""), chapters[parent], short])
            db.execute("INSERT INTO search(docid,head,body,words) VALUES(?,?,?,?)",
                       (number, " ".join(stems(unit["heading"])), " ".join(stems(body)), " ".join(stems(words))))

    known = {uid for (uid,) in db.execute("SELECT uid FROM articles")}
    errors, skipped = [], 0
    for rule in hints["rules"]:
        uids = [current(uid) for uid in rule["uids"]]
        missing = [uid for uid in uids if uid not in known]
        if missing and strict:
            errors.append(f"подсказка ссылается на статью, которой нет: {' '.join(missing)}")
        uids = [uid for uid in uids if uid in known]
        skipped += not uids
        if uids:
            db.execute("INSERT INTO hints VALUES(?,?)", (rule["pattern"], " ".join(uids)))
    for uid, summary in config["summaries"].items():
        if uid in known:
            db.execute("INSERT INTO summaries VALUES(?,?,?)", (uid, summary["uz"], summary["ru"]))
        elif strict:
            errors.append(f"нет статьи для краткого ответа: {uid}")
    db.executemany("INSERT INTO dictionary VALUES(?,?)", hints["dictionary"].items())
    checked = base.execute("SELECT min(status_checked) FROM acts WHERE level IN ('A','B')").fetchone()[0]
    db.execute("INSERT INTO meta VALUES('source',?)", (source.name,))
    db.execute("INSERT INTO meta VALUES('checked',?)", (checked[:10],))
    db.execute("INSERT INTO search(search) VALUES('optimize')")
    db.commit()

    was = {uid: (lex, title) for uid, lex, title in before.execute("SELECT uid,lex,short FROM articles JOIN acts ON acts.id=act")}
    have = {lex for (lex,) in db.execute("SELECT lex FROM acts")}
    lost_acts = {title for lex, title in was.values() if lex not in have}
    lost = sorted(uid for uid, (lex, _) in was.items() if lex in have and current(uid) not in known)
    screens = {uid: place for uid, place in used_by_app().items() if uid not in known}
    if strict:
        errors += [f"{place}: нет статьи {uid}" for uid, place in screens.items()]
        if len(lost) > len(was) / 100:
            errors.append(f"пропало статей прежней базы: {len(lost)}")
    changed = sum(1 for uid, body in before.execute("SELECT uid,body FROM articles")
                  if current(uid) in known and squeeze(body) != squeeze(
                      db.execute("SELECT body FROM articles WHERE uid=?", (current(uid),)).fetchone()[0]))
    result = dict(acts=len(have), articles=number, rules=len(hints["rules"]) - skipped, checked=checked[:10],
                  new_acts=[title for lex, title in db.execute("SELECT lex,short_ru FROM acts ORDER BY id")
                            if lex not in {row[0] for row in was.values()}],
                  lost_acts=sorted(lost_acts), lost_articles=lost, changed_text=changed,
                  without_articles=without_articles, not_in_force=not_in_force, errors=errors)
    db.execute("VACUUM")
    damage = db.execute("PRAGMA integrity_check").fetchone()[0]
    db.close()
    if damage != "ok":
        errors.append(f"база повреждена: {damage}")
    if errors:
        part.unlink()
    else:
        part.replace(target)
    return result


def squeeze(text):
    return re.sub(r"\s+", "", text)


def chapter(base, unit_id):
    """Название главы, а если глав нет, то раздела, как в прежней базе."""
    while unit_id is not None:
        kind, heading, unit_id = base.execute("SELECT kind,heading,parent_id FROM units WHERE id=?", (unit_id,)).fetchone()
        if kind in ("chapter", "section"):
            return heading
    return ""


def names_from_list(data=DATA):
    path = data / "lists/B_demo.json"
    rows = json.loads(path.read_text(encoding="utf-8"))["rows"] if path.exists() else []
    return {row["lex_id"]: (row.get("name_uz", ""), row["name_ru"]) for row in rows if row.get("name_ru")}


def main():
    source = DATA / "lexsim_demo.sqlite"
    if not source.exists():
        raise Stop("демо-набора ещё нет, сначала: python -X utf8 tools\\lexcrawl\\run.py demo")
    target = APP / "law_new.db"
    result = export(source, target, names=names_from_list())
    (APP / "law_new.json").write_text(json.dumps(result, ensure_ascii=False, indent=1), encoding="utf-8")
    for key, value in result.items():
        print(f"{key}: {value}")
    if result["errors"]:
        raise Stop("база для приложения не готова, прежний файл law_new.db не тронут")
    print(f"{target} {target.stat().st_size / 1e6:.1f} МБ")


if __name__ == "__main__":
    try:
        main()
    except Stop as reason:
        sys.exit(f"ОСТАНОВКА: {reason}")
