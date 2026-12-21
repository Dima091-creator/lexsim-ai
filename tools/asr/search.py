"""Распознанный текст -> настоящий поиск приложения -> место верной статьи. Нейросеть не вызывается.

    python -X utf8 tools/asr/search.py <пустая папка для копии проекта>

Копия проекта собирается без ключей, APK не создаётся. Всегда считается и строка «эталон»: это потолок для любого кандидата.
"""
import json
import shutil
import subprocess
import sys
from pathlib import Path

from norm import latin
from run import RESULTS, ROOT, items

def old_base():
    """Прежняя база: после switch.py new в приложении стоит новая, а прежняя лежит в резервной копии."""
    state = ROOT / "data/lexdb/app/switch.json"
    if state.exists():
        return ROOT / "data/lexdb/app" / json.loads(state.read_text(encoding="utf-8"))["backup"]
    return ROOT / "app/src/main/assets/law.db"


BASES = {"old": old_base(), "new": ROOT / "data/lexdb/app/law_new.db"}


def prepare(copy):
    skip = shutil.ignore_patterns("build", ".gradle", ".kotlin", "assets", "test", "testDebug", "*.apk")
    for name in ("app", "voicecore", "gradle"):
        shutil.copytree(ROOT / name, copy / name, ignore=skip, dirs_exist_ok=True)
    for name in ("build.gradle.kts", "settings.gradle.kts", "gradle.properties", "gradlew", "gradlew.bat"):
        shutil.copy(ROOT / name, copy)
    sdk = [line for line in (ROOT / "local.properties").read_text(encoding="utf-8").splitlines() if line.startswith("sdk.dir")]
    (copy / "local.properties").write_text("\n".join(sdk), encoding="utf-8")  # ключи в копию не попадают
    test = copy / "app/src/test/java/uz/lexsim/app"
    test.mkdir(parents=True, exist_ok=True)
    shutil.copy(Path(__file__).with_name("AsrSearchTest.kt"), test)
    (copy / "asr").mkdir(exist_ok=True)
    for name, path in BASES.items():
        shutil.copy(path, copy / "asr" / f"{name}.db")


def main():
    copy = Path(sys.argv[1]).resolve()
    prepare(copy)
    questions = {item["id"]: item for item in items() if item["set"] in ("lit", "ru") and item["uids"]}
    texts = [("эталон", name, item["text"]) for name, item in questions.items()]
    for path in sorted(RESULTS.glob("*.jsonl")):
        texts += [(path.stem, row["id"], row["text"]) for row in map(json.loads, path.read_text(encoding="utf-8").splitlines()) if row["id"] in questions]

    def line(candidate, name, text):
        if questions[name]["lang"] == "uz":
            text = latin(text.lower())
        return "\t".join([candidate, name, " ".join(questions[name]["uids"]), " ".join(text.split())])

    (copy / "asr/input.tsv").write_text("\n".join(line(*row) for row in texts), encoding="utf-8")
    (copy / "asr/output.tsv").unlink(missing_ok=True)
    subprocess.run([copy / "gradlew.bat", ":app:testDebugUnitTest", "--tests", "*AsrSearchTest*", "--offline", "--console=plain", "--rerun"], cwd=copy, check=True)
    found = [row.split("\t") for row in (copy / "asr/output.tsv").read_text(encoding="utf-8").splitlines()]
    RESULTS.mkdir(parents=True, exist_ok=True)
    (RESULTS / "search.tsv").write_text("\n".join("\t".join(row) for row in found), encoding="utf-8")
    print("база\tвариант\tнабор\tпервая\tсреди 6\tсреди 30\tвсего")
    for base, candidate, name in dict.fromkeys((row[0], row[1], row[2].split("_")[0]) for row in found):
        part = [(int(row[3]), int(row[4])) for row in found if (row[0], row[1], row[2].split("_")[0]) == (base, candidate, name)]
        print(base, candidate, name, sum(a == 1 for a, _ in part), sum(a > 0 for a, _ in part), sum(b > 0 for _, b in part), len(part), sep="\t")


if __name__ == "__main__":
    main()
