"""Загрузка по уровням со сборкой, проверкой и коротким отчётом.

    python -X utf8 tools/lexcrawl/run.py demo    # набор для защиты: кодексы, главные законы, Пленум
    python -X utf8 tools/lexcrawl/run.py all     # полная база: A → B → C → D, ночью частями по 3 часа
    python -X utf8 tools/lexcrawl/run.py doc -8673278    # докачать только названные документы, без сборки

Повторный запуск продолжает с места остановки, скачанное не качается снова.
Код выхода: 0 — всё готово, 3 — вышло время части, запустите ещё раз, 2 — ОСТАНОВКА, нужен человек.
"""
import argparse
import contextlib
import ctypes
import datetime
import json
import random
import re
import sys
import time
from dataclasses import dataclass

import fetch
from build import DEMO, LEVELS, build
from check import check
from net import HERE, Client, Lock, NotFound, Stop, TimeUp, user_agent

sys.path.insert(0, str(HERE.parent / "import"))
from textnorm import norm  # noqa: E402

NAMES = dict(A="Конституция и кодексы", B="Законы", C="Пленум Верховного суда", D="Президент и Кабмин по темам граждан")
LAW, SUPREME_COURT = 3968, 2328
COPIES = 10


@dataclass
class Plan:
    name: str  # файл базы
    lists: dict  # уровень: файл списка
    report: str
    title: str
    prefix: str = ""


ALL = Plan("lexsim_full", LEVELS, "LEXDB_LEVELS.md", "Загрузка по уровням")
FOR_JURY = Plan("lexsim_demo", DEMO, "LEXDB_DEMO.md", "Демо-набор для защиты", "demo_")


def choose_laws(rows, rules):
    """Главные законы по названиям. Возвращает (выбранные строки, названия, для которых закона нет)."""
    unwanted, chosen, absent = re.compile(rules["not_a_law_text"]), {}, []
    titles = [(norm(row["title"]), row) for row in rows]
    for group, items in rules["laws"].items():
        for pattern, name in items:
            found = [row for title, row in titles if re.match(pattern, title) and not unwanted.search(title)]
            for row in found:
                chosen.setdefault(row["lex_id"], dict(row, form_id=LAW, group=group, name_ru=name))
            if not found and not any(name == edition[2] for edition in rules["new_editions"].values()):
                absent.append(f"{group}: {name}")
    for title, row in titles:
        edition = rules["new_editions"].get(str(row["lex_id"]))
        if edition:
            chosen[row["lex_id"]] = dict(row, form_id=LAW, group=edition[0], name_uz=edition[1], name_ru=edition[2])
        elif row["lex_id"] in rules["keep_ids"]:
            chosen.setdefault(row["lex_id"], dict(row, form_id=LAW, group="Уже есть в приложении", name_ru=""))
    return list(chosen.values()), absent


def choose_plenum(rows, rules):
    """Постановления Пленума, кроме уголовных и экономических."""
    skip = re.compile(rules["plenum_skip"])
    plenum = [row for row in rows if "plenum" in (row["requisites"] + row["title"]).lower()]
    return [row for row in plenum if not skip.search(norm(row["title"]))], [row for row in plenum if skip.search(norm(row["title"]))]


def describe(level, rows, left, left_title):
    """Список уровня для человека."""
    out = [f"## {NAMES[level]}: {len(rows)}", ""]
    for group in dict.fromkeys(row["group"] for row in rows):
        out += [f"### {group}", ""] + [f"- [{row['title']}](https://lex.uz/uz/docs/{row['lex_id']})"
                                       + (f" — {row['name_ru']}" if row["name_ru"] else "") + f". {row['requisites']}"
                                       for row in rows if row["group"] == group] + [""]
    out += [f"### {left_title}: {len(left)}", ""] + [f"- {item}" for item in left] + [""]
    return "\n".join(out)


def collect_demo(client, level, path):
    rules = json.loads((HERE / "demo.json").read_text(encoding="utf-8"))
    where = dict(form_id=LAW) if level == "B" else dict(body_id=SUPREME_COURT)
    every = fetch.read_list(client, dict(lang=4, status="Y", minor="N", **where))
    if level == "B":
        rows, left = choose_laws(every, rules)
        left_title = "Действующего закона с таким названием в списке нет"
    else:
        rows, left = choose_plenum(every, rules)
        left, left_title = [row["title"] for row in left], "Не взяты: уголовные и экономические дела"
        rows = [dict(row, group="Пленум", name_ru="") for row in rows]
    if len(rows) < 5:
        raise Stop(f"для уровня {level} отобрано только {len(rows)} из {len(every)}, нужен взгляд на список")
    print(f"{NAMES[level]}: отобрано {len(rows)} из {len(every)} действующих", flush=True)
    path.with_suffix(".md").write_text(describe(level, rows, left, left_title), encoding="utf-8")
    return rows


def collect(client, level, file):
    """Список уровня: готовый файл или один раз с сайта."""
    path = fetch.DATA / f"lists/{file}.json"
    if path.exists():
        return json.loads(path.read_text(encoding="utf-8"))["rows"]
    query = dict(lang=4, status="Y")
    if file.endswith("_demo"):
        rows = collect_demo(client, level, path)
    elif level == "B":
        rows = fetch.read_list(client, dict(query, form_id=LAW))
        amending = {row["lex_id"] for row in fetch.read_list(client, dict(query, form_id=LAW, minor="Y"))}
        rows = [dict(row, form_id=LAW, hidden=row["lex_id"] in amending or "ratifikatsiya" in row["title"].lower()) for row in rows]
        print(f"Законов {len(rows)}, из них скрытых (поправки и ратификации) {sum(row['hidden'] for row in rows)}", flush=True)
    elif level == "C":
        every = fetch.read_list(client, dict(query, body_id=SUPREME_COURT))
        rows = [row for row in every if "plenum" in (row["requisites"] + row["title"]).lower()]
        print(f"Актов Верховного суда {len(every)}, из них Пленума {len(rows)}", flush=True)
        if len(rows) < len(every) / 4:
            raise Stop(f"постановлений Пленума подозрительно мало: {len(rows)} из {len(every)}, нужен взгляд на список")
    else:
        raise Stop(f"нет списка {path}")
    path.write_text(json.dumps(dict(checked=fetch.now(), rows=rows), ensure_ascii=False, indent=1), encoding="utf-8")
    return rows


def second_copies(client, file, rows):
    """Вторые копии случайных документов уровня, языки чередуются."""
    seen, folder = fetch.load_manifest(), fetch.DATA / "check" / file
    folder.mkdir(parents=True, exist_ok=True)
    ready = [row["lex_id"] for row in rows if seen.get((row["lex_id"], "uz"), {}).get("file")]
    for number, lex_id in enumerate(random.Random(file).sample(ready, min(COPIES, len(ready)))):
        lang = "ru" if number % 2 and seen.get((lex_id, "ru"), {}).get("file") else "uz"
        path = folder / f"{lex_id}_{lang}.html"
        if not path.exists():
            try:
                page, _ = client.get(seen[lex_id, lang]["url"])
            except NotFound:
                continue
            if fetch.complete(page):
                path.write_bytes(page.encode("utf-8"))


def report(plan, level, result):
    """Короткий отчёт в docs, подробности остаются в data/lexdb/reports."""
    folder = fetch.DATA / "reports"
    (folder / f"{plan.prefix}{level}.json").write_text(
        json.dumps(dict(result, at=fetch.now()), ensure_ascii=False, indent=1), encoding="utf-8")
    out = [f"# {plan.title}", "", "Файл создаёт `run.py`. Полные журналы проверки лежат в `data/lexdb/reports`.", ""]
    for name in plan.lists:
        path = folder / f"{plan.prefix}{name}.json"
        if not path.exists():
            continue
        saved = json.loads(path.read_text(encoding="utf-8"))
        out += [f"## {name}. {NAMES[name]}", "", f"{saved['at'][:16].replace('T', ' ')}. "
                + ("Проверка пройдена." if not saved["errors"] else "**ОСТАНОВКА: проверка не пройдена.**"), "",
                "| Что | Сколько |", "|---|---:|", *[f"| {key} | {value} |" for key, value in saved["facts"].items()], ""]
        for title, items in (("Ошибки", saved["errors"]), ("Замечания", saved["warnings"])):
            if items:
                out += [f"{title}: {len(items)}", "", *[f"- {item}" for item in items[:20]]]
                out += ([f"- … остальные в `data/lexdb/reports/{plan.prefix}{name}.txt`"] if len(items) > 20 else []) + [""]
    (fetch.DOCS / plan.report).write_text("\n".join(out), encoding="utf-8")


def passed(plan, level):
    path = fetch.DATA / f"reports/{plan.prefix}{level}.json"
    return path.exists() and not json.loads(path.read_text(encoding="utf-8"))["errors"]


def verify(plan, level, failed):
    with (fetch.DATA / f"reports/{plan.prefix}{level}.txt").open("w", encoding="utf-8") as log, contextlib.redirect_stdout(log):
        result = check(fetch.DATA, level, failed, lists=plan.lists, name=plan.name)
    report(plan, level, result)
    facts = result["facts"]
    print(f"Уровень {level}: актов {facts['актов']}, сверка {facts['сверка: совпало']} из {facts['сверка: всего']}, "
          f"ошибок {len(result['errors'])}, замечаний {len(result['warnings'])}", flush=True)
    return result["errors"]


def work(client, plan=ALL):
    (fetch.DATA / "reports").mkdir(parents=True, exist_ok=True)
    todo = [level for level in plan.lists if not passed(plan, level)]
    failed, errors = {}, []

    def load(level):
        print(f"=== Уровень {level}: {NAMES[level]}, {datetime.datetime.now():%H:%M}", flush=True)
        rows = collect(client, level, plan.lists[level])
        failed[level] = fetch.download(client, [row for row in rows if row["lex_id"] not in fetch.deferred()])
        second_copies(client, plan.lists[level], rows)

    def assemble():
        print("Сборка и проверка базы…", flush=True)
        started = time.monotonic()
        build(fetch.DATA, plan.lists, plan.name)
        print(f"Собрано за {time.monotonic() - started:.0f} с", flush=True)

    if plan is ALL:  # после каждого уровня проверка, ошибка останавливает следующий
        for level in todo:
            load(level)
            assemble()
            errors = verify(plan, level, failed[level])
            if errors:
                raise Stop(f"проверка уровня {level} не пройдена: " + "; ".join(errors[:3]))
    elif todo:  # набор маленький: сначала всё скачать, потом один раз собрать и проверить
        for level in todo:
            load(level)
        assemble()
        for level in todo:
            errors += [f"{level}: {error}" for error in verify(plan, level, failed[level])]
        if errors:
            raise Stop("проверка не пройдена: " + "; ".join(errors[:3]))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("what", choices=["demo", "all", "doc"])
    parser.add_argument("ids", nargs="*", type=int)
    args = parser.parse_args()
    if (args.what == "doc") != bool(args.ids):
        parser.error("номера документов нужны только для doc")
    plan = FOR_JURY if args.what == "demo" else ALL
    client = Client(user_agent())
    if sys.platform == "win32":  # пока программа работает, компьютер не засыпает сам
        ctypes.windll.kernel32.SetThreadExecutionState(0x80000001)
    code = 0
    with Lock():
        try:
            if args.ids:
                failed = fetch.download(client, [dict(lex_id=lex_id, title="") for lex_id in args.ids])
                print("\n".join(f"НЕ СКАЧАН {lex_id}: {reason}" for lex_id, reason in failed) or "ДОКУМЕНТЫ СКАЧАНЫ")
                return 0
            work(client, plan)
            print("ДЕМО-НАБОР ГОТОВ" if plan is FOR_JURY else "ВСЕ УРОВНИ ГОТОВЫ")
        except TimeUp:
            code = 3
            print("ЧАСТЬ ЗАКОНЧЕНА: прошло 3 часа. Запустите эту же команду ещё раз, она продолжит.")
        except Stop as reason:
            code = 2
            print(f"ОСТАНОВКА: {reason}")
        finally:
            print(f"Запросов: {client.requests}, пауза {client.pause:.1f} с. " + "; ".join(client.events[-5:]))
    return code


if __name__ == "__main__":
    sys.exit(main())
