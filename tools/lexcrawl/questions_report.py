"""Таблица 20 вопросов граждан: docs/LEXDB_QUESTIONS.md из data/lexdb/app/questions_old.tsv и questions_new.tsv.

    python -X utf8 tools/lexcrawl/questions_report.py
"""
import json

from net import DATA, HERE, ROOT
from to_app import OLD, current, read_only

BASES = {"old": "прежняя база", "new": "новая база"}


def load(path):
    rows = [line.split("\t") for line in path.read_text(encoding="utf-8").splitlines()]
    return {(int(row[1]), row[2]): (int(row[3]), row[5].split() if len(row) > 5 else []) for row in rows if row[0] == "Q"}


def full(path, questions):
    """Полный путь с нейросетью: {(номер, язык): (статья найдена, статья указана в ответе)}."""
    result = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        row = json.loads(line)
        expected = set(questions[row["n"] - 1]["expected"])
        result[row["n"], row["lang"]] = (bool(expected & set(map(current, row["found"]))), bool(expected & set(map(current, row["sources"]))))
    return result


def scheme(label):
    """Проба новой схемы: 30 кандидатов по запросам нейросети и выбор из них."""
    table, choice = DATA / "app/recall.tsv", DATA / "app/select-citizen_questions_2.jsonl"
    if not table.exists() or not choice.exists():
        return []
    rows = [line.split("\t") for line in table.read_text(encoding="utf-8").splitlines()[1:]]
    rows = [row for row in rows if row[0] == "new"]
    local = {(row[1], row[2], int(row[3])): int(row[4]) for row in rows}
    out = ["## Проба новой схемы на новой базе", "",
           "Схема: нейросеть пишет три запроса, поиск собирает 30 кандидатов, нейросеть выбирает до четырёх статей. "
           "Запросы получены от gpt-oss-20b по десять вопросов за обращение, потому что дневной лимит не позволял спрашивать по одному.", "",
           "| Набор | Язык | Сейчас среди шести | Новая схема: среди 30 |", "|---|---|---:|---:|"]
    for name, title in (("citizen_questions", "те же 20"), ("citizen_questions_2", "новые 20")):
        for lang in ("ru", "uz"):
            part = [row for row in rows if row[1:3] == [name, lang]]
            out.append(f"| {title} | {lang.upper()} | {sum(row[4] != '0' for row in part)} из {len(part)} | {sum(row[5] != '0' for row in part)} из {len(part)} |")
    questions = json.loads((HERE / "citizen_questions_2.json").read_text(encoding="utf-8"))
    picked = [json.loads(line) for line in choice.read_text(encoding="utf-8").splitlines()]
    out += ["", "Выбор из 30 проверен на новых 20 вопросах, нечётные по-русски, чётные по-узбекски. Ответы по выбранным статьям не прогонялись.", "",
            "| № | Вопрос | Верная статья | Сейчас среди шести | Среди 30 | Среди выбранных |", "|---:|---|---|---:|---:|---:|"]
    mark = lambda place: str(place) if place else "**нет**"
    now = [local["citizen_questions_2", row["lang"], row["n"]] for row in picked]
    for row, place in zip(picked, now):
        expected = "; ".join(map(label, questions[row["n"] - 1]["expected"]))
        out.append(f"| {row['n']} | {row['question']} | {expected} | {mark(place)} | {mark(row['candidate_place'])} | {mark(row['chosen_place'])} |")
    out += [f"| | **Итого** | | {sum(p > 0 for p in now)} | {sum(r['candidate_place'] > 0 for r in picked)} | {sum(r['chosen_place'] > 0 for r in picked)} |", ""]
    return out


def main():
    questions = json.loads((HERE / "citizen_questions.json").read_text(encoding="utf-8"))
    runs = {name: load(path) for name in BASES if (path := DATA / f"app/questions_{name}.tsv").exists()}
    answers = {name: full(path, questions) for name in BASES if (path := DATA / f"app/full_{name}.jsonl").exists()}
    shorts = dict(read_only(OLD).execute("SELECT lex,short_ru FROM acts"))
    if (DATA / "app/law_new.db").exists():
        shorts = dict(read_only(DATA / "app/law_new.db").execute("SELECT lex,short_ru FROM acts")) | shorts

    def label(uid):
        lex, key = uid.split(":")[1], uid.split(":m")[1].split("_")[0]
        return f"{shorts.get(lex, lex)}, ст. {key}"

    out = ["# 20 вопросов граждан: находит ли поиск верную статью", "",
           "Файл создаёт `tools/lexcrawl/questions_report.py`. Вопросы и верные статьи записаны до первого запуска поиска, "
           "поиск под них не настраивали.", "",
           "## Без нейросети", "", "Работал настоящий поиск приложения (`LawBase.search`), он показывает шесть статей.", "",
           "| База | Язык | Первое место | В первой тройке | Среди шести |", "|---|---|---:|---:|---:|"]
    for name, rows in runs.items():
        for lang in ("ru", "uz"):
            places = [rows[number, lang][0] for number in range(1, len(questions) + 1)]
            out.append(f"| {BASES[name]} | {lang.upper()} | {places.count(1)} | {sum(0 < p < 4 for p in places)} | "
                       f"{sum(p > 0 for p in places)} из {len(places)} |")
    out += ["", "## Полный путь с gpt-oss", "", "Нынешняя цепочка приложения: переписать вопрос, найти, ответить.", "",
            "| База | Язык | Спрошено | Статья найдена | Статья указана в ответе |", "|---|---|---:|---:|---:|"]
    for name, rows in answers.items():
        for lang in ("ru", "uz"):
            part = [value for (_, language), value in rows.items() if language == lang]
            out.append(f"| {BASES[name]} | {lang.upper()} | {len(part)} из {len(questions)} | {sum(x[0] for x in part)} | {sum(x[1] for x in part)} |")
    for name in BASES:
        if name not in answers:
            out.append(f"| {BASES[name]} | RU и UZ | 0 из {len(questions)} | не прогонялось | не прогонялось |")
    head = [f"{BASES[name]} {lang.upper()}" for name in runs for lang in ("ru", "uz")]
    head += [f"ответ, {BASES[name]} {lang.upper()}" for name in answers for lang in ("ru", "uz")]
    out += ["", "## По вопросам", "", "Число — место верной статьи среди шести, «нет» — её там нет. В столбцах «ответ» видно, "
            "указана ли верная статья в ответе нейросети, «—» значит, что вопрос не прогонялся.", "",
            "| № | Тема | Вопрос | Верная статья | " + " | ".join(head) + " |", "|---:|---|---|---|" + "---:|" * len(head)]
    misses = []
    for number, question in enumerate(questions, 1):
        cells = []
        for name, rows in runs.items():
            for lang in ("ru", "uz"):
                place, found = rows[number, lang]
                cells.append(str(place) if place else "**нет**")
                if not place:
                    misses.append(f"| {number} | {BASES[name]} | {question[lang]} | {label(found[0]) if found else 'ничего'} |")
        for rows in answers.values():
            cells += [("да" if rows[number, lang][1] else "**нет**") if (number, lang) in rows else "—" for lang in ("ru", "uz")]
        out.append(f"| {number} | {question['topic']} | {question['ru']}<br>{question['uz']} | "
                   f"{'; '.join(label(uid) for uid in question['expected'])} | {' | '.join(cells)} |")
    out += ["", "## Что поиск без нейросети поставил первым, когда верной статьи не нашёл", "", "| № | База | Вопрос | Первая найденная |",
            "|---:|---|---|---|", *misses, ""]
    out += scheme(label)
    (ROOT / "docs/LEXDB_QUESTIONS.md").write_text("\n".join(out), encoding="utf-8")


if __name__ == "__main__":
    main()
