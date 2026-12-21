"""Итог прогона новой схемы с ответами: python -X utf8 tools/lexcrawl/score_wide.py <папка с wide-new-*.jsonl>"""
import json
import sys
from pathlib import Path

from net import HERE

for name, title in (("citizen_questions", "те же 20"), ("citizen_questions_2", "новые 20")):
    path = Path(sys.argv[1]) / f"wide-new-{name}.jsonl"
    if not path.exists():
        continue
    questions = json.loads((HERE / f"{name}.json").read_text(encoding="utf-8"))
    rows = [json.loads(line) for line in path.read_text(encoding="utf-8").splitlines()]
    total = dict(candidates=0, found=0, sources=0)
    for row in rows:
        expected = set(questions[row["n"] - 1]["expected"])
        hits = {key: bool(expected & set(row[key])) for key in total}
        for key, hit in hits.items():
            total[key] += hit
        print(row["n"], row["lang"], *("да" if hit else "НЕТ" for hit in hits.values()), row["kind"], row["model"][-4:], row["question"][:70], row["sources"])
    print(f"{title}: спрошено {len(rows)}, среди 30 — {total['candidates']}, выбрана — {total['found']}, указана в ответе — {total['sources']}, "
          f"запросов {sum(row['calls'] for row in rows)}, токенов {sum(row['tokens'] for row in rows)}")
