"""Сводка по готовым результатам: python -X utf8 tools/asr/score.py

Читает data/asr_test/results/*.jsonl и search.tsv, пишет таблицы в data/asr_test/results/summary.md.
Выводы для docs/ASR_REPORT.md пишет человек, а не этот файл.
"""
import json
import math
from collections import Counter
from pathlib import Path
from statistics import median

import jiwer

from norm import normalize, script

ROOT = Path(__file__).resolve().parents[2]
RESULTS = ROOT / "data/asr_test/results"
SETS = {"lit": "ваш голос, узбекский", "ru": "ваш голос, русский", "sofi-uz": "Sofi-UZ, 11 записей", "xorazm": "ваш голос, хорезмский"}


def rate(pairs):
    """WER и CER по всему набору: сумма ошибок делится на общую длину эталонов."""
    truth, answers = map(list, zip(*pairs))
    return jiwer.wer(truth, answers), jiwer.cer(truth, answers)


def percentile(values, share):
    values = sorted(values)
    return values[max(0, math.ceil(len(values) * share / 100) - 1)]


def load():
    runs = {}
    for path in sorted(RESULTS.glob("*.jsonl")):
        runs[path.stem] = {row["id"]: row for row in map(json.loads, path.read_text(encoding="utf-8").splitlines())}
    return runs


def quality(truth, runs):
    out = []
    for name, title in SETS.items():
        items = [item for item in truth.values() if item["set"] == name and item["text"]]
        rows = []
        for candidate, answers in runs.items():
            part = [(item, answers[item["id"]]) for item in items if item["id"] in answers]
            if not part:
                continue
            pairs = [(normalize(item["text"], item["lang"]), normalize(row["text"], item["lang"])) for item, row in part]
            wer, cer = rate(pairs)
            kinds = ", ".join(f"{kind} {count}" for kind, count in Counter(script(row["text"]) for _, row in part).most_common())
            times = [row["wait_s"] for _, row in part]
            rows.append((wer, f"| {candidate} | {len(part)} | **{wer:.1%}** | {cer:.1%} | {kinds} | {median(times):.2f} | {percentile(times, 95):.2f} |"))
        if rows:
            out += ["", f"### {title}", "", "| Вариант | Записей | Ошибки в словах | Ошибки в буквах | Письменность | Медиана, с | P95, с |",
                    "|---|---:|---:|---:|---|---:|---:|", *(line for _, line in sorted(rows))]
    return out


def search():
    path = RESULTS / "search.tsv"
    if not path.exists():
        return []
    found = [row.split("\t") for row in path.read_text(encoding="utf-8").splitlines()]
    out = ["", "## Поиск приложения по распознанному тексту, без нейросети", "",
           "| Вариант | Набор | Первое место | Среди 6 | Среди 30, прежняя база | Первое место | Среди 6 | Среди 30, новая база |", "|---|---|---:|---:|---:|---:|---:|---:|"]
    groups = dict.fromkeys((row[1], row[2].split("_")[0]) for row in found)
    lines = []
    for candidate, name in groups:
        cell = {}
        for base in ("old", "new"):
            places = [(int(row[3]), int(row[4])) for row in found if (row[0], row[1], row[2].split("_")[0]) == (base, candidate, name)]
            cell[base] = places
        old, new = cell["old"], cell["new"]
        lines.append((name, -sum(b > 0 for _, b in old), candidate,
                      f"| {candidate} | {name} | {sum(a == 1 for a, _ in old)} | {sum(a > 0 for a, _ in old)} | "
                      f"{sum(b > 0 for _, b in old)} из {len(old)} | {sum(a == 1 for a, _ in new)} | {sum(a > 0 for a, _ in new)} | {sum(b > 0 for _, b in new)} из {len(new)} |"))
    out += [line for *_, line in sorted(lines)]
    out += ["", "Новая база стоит в приложении с 21.12 09:12. Прежняя взята из резервной копии switch.py."]
    return out


def phrases(truth, runs):
    out = ["", "## Каждая фраза", "", "Число — доля ошибок в словах для этой фразы после нормализации."]
    for name, title in SETS.items():
        items = [item for item in truth.values() if item["set"] == name and item["text"] and any(item["id"] in r for r in runs.values())]
        if not items:
            continue
        out += ["", f"### {title}"]
        for item in items:
            label = item["id"] if name != "sofi-uz" else item["id"][:8]
            out += ["", f"**{label}.** Эталон: {item['text']}", "", "| Вариант | Ошибки | Распознано |", "|---|---:|---|"]
            rows = []
            for candidate, answers in runs.items():
                if item["id"] in answers:
                    text = answers[item["id"]]["text"]
                    error = jiwer.wer(normalize(item["text"], item["lang"]), normalize(text, item["lang"]))
                    rows.append((error, candidate, f"| {candidate} | {error:.0%} | {text.strip() or '(пусто)'} |"))
            out += [line for *_, line in sorted(rows)]
    return out


def main():
    from run import items
    truth = {item["id"]: item for item in items()}
    runs = load()
    text = "\n".join(["## Качество и время", *quality(truth, runs), *search(), *phrases(truth, runs)]) + "\n"
    (RESULTS / "summary.md").write_text(text, encoding="utf-8")
    print(text[:6000])


if __name__ == "__main__":
    main()
