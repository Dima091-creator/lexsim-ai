"""Создаёт data/asr_test/manifest.csv: python -X utf8 tools/asr/manifest.py

Вопросы берутся из tools/lexcrawl/citizen_questions.json. Готовый файл не перезаписывается:
эталоны для xorazm вписывает владелец.
"""
import csv
import json
import sqlite3
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PATH = ROOT / "data/asr_test/manifest.csv"
FIELDS = ["file", "lang", "text", "question", "article", "uids"]
RU = [1, 8, 12, 13, 16]  # русские вопросы, которые поиск без нейросети находит
XORAZM = 10


def rows():
    questions = json.loads((ROOT / "tools/lexcrawl/citizen_questions.json").read_text(encoding="utf-8"))
    base = sqlite3.connect((ROOT / "app/src/main/assets/law.db").as_uri() + "?mode=ro&immutable=1", uri=True)
    shorts = dict(base.execute("SELECT lex,short_ru FROM acts"))

    def row(file, lang, number):
        question = questions[number - 1]
        names = [f"{shorts[uid.split(':')[1]]}, ст. {uid.split(':m')[1]}" for uid in question["expected"]]
        return dict(file=file, lang=lang, text=question[lang], question=number, article="; ".join(names), uids=" ".join(question["expected"]))

    yield from (row(f"lit/lit_{n:02}.wav", "uz", n) for n in range(1, len(questions) + 1))
    yield from (dict(file=f"xorazm/xorazm_{n:02}.wav", lang="uz", text="") for n in range(1, XORAZM + 1))
    yield from (row(f"ru/ru_{n:02}.wav", "ru", question) for n, question in enumerate(RU, 1))


def read():
    with PATH.open(encoding="utf-8-sig", newline="") as source:
        head = source.readline()
        source.seek(0)
        return list(csv.DictReader(source, delimiter=";" if head.count(";") > head.count(",") else ","))


if __name__ == "__main__":
    if PATH.exists():
        raise SystemExit(f"{PATH} уже есть, не трогаю")
    with PATH.open("w", encoding="utf-8-sig", newline="") as out:  # так кириллицу и столбцы верно открывает Excel
        writer = csv.DictWriter(out, FIELDS, delimiter=";")
        writer.writeheader()
        writer.writerows(rows())
    print(PATH, len(read()), "строк")
