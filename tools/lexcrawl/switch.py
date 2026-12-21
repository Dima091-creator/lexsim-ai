"""Меняет базу законов в приложении на новую и обратно.

    python -X utf8 tools/lexcrawl/switch.py status
    python -X utf8 tools/lexcrawl/switch.py new
    python -X utf8 tools/lexcrawl/switch.py old

Меняется один файл app/src/main/assets/law.db. Перед заменой прежний файл копируется
в data/lexdb/app и сверяется по SHA-256. После замены приложение надо собрать заново.
"""
import argparse
import hashlib
import json
import os
import shutil
import sys

from net import DATA, ROOT, Stop


class Switch:
    def __init__(self, asset=ROOT / "app/src/main/assets/law.db", folder=DATA / "app"):
        self.asset, self.folder, self.state = asset, folder, folder / "switch.json"
        self.fresh = folder / "law_new.db"

    def saved(self):
        return json.loads(self.state.read_text(encoding="utf-8")) if self.state.exists() else None

    def status(self):
        """Возвращает old, new или changed: после переключения файл поменял кто-то другой."""
        saved, now = self.saved(), digest(self.asset)
        if saved is None or now == saved["old"]:
            return "old"
        return "new" if now == saved["new"] else "changed"

    def place(self, source, expected):
        part = self.folder / "law.part"
        shutil.copyfile(source, part)
        if digest(part) != expected:
            part.unlink()
            raise Stop(f"копия {source.name} не совпала с исходным файлом, приложение не тронуто")
        os.replace(part, self.asset)

    def new(self):
        if not self.fresh.exists():
            raise Stop("новой базы ещё нет, сначала: python -X utf8 tools\\lexcrawl\\to_app.py")
        if self.status() == "changed":
            raise Stop("law.db в приложении поменял кто-то другой после переключения, нужен человек")
        now, fresh = digest(self.asset), digest(self.fresh)
        if now == fresh:
            return "новая база уже стоит"
        old = self.saved()["old"] if self.status() == "new" else now
        backup = self.folder / f"law_old_{old[:12]}.db"
        if not backup.exists():
            shutil.copyfile(self.asset, backup)
        if digest(backup) != old:
            raise Stop(f"резервная копия {backup.name} не совпала с базой приложения, приложение не тронуто")
        self.state.write_text(json.dumps(dict(old=old, new=fresh, backup=backup.name), indent=1), encoding="utf-8")
        self.place(self.fresh, fresh)
        return f"стоит новая база, прежняя сохранена: {backup}"

    def old(self):
        status, saved = self.status(), self.saved()
        if status == "old":
            return "прежняя база и так стоит"
        if status == "changed":
            raise Stop("law.db в приложении поменял кто-то другой после переключения, нужен человек")
        self.place(self.folder / saved["backup"], saved["old"])
        return "прежняя база возвращена"


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("what", choices=["status", "new", "old"])
    what, switch = parser.parse_args().what, Switch()
    if what == "status":
        print({"old": "стоит прежняя база", "new": "стоит новая база", "changed": "стоит файл, которого я не ставил"}[switch.status()])
    else:
        print(getattr(switch, what)())
        print("Чтобы база попала в приложение, соберите APK заново.")


if __name__ == "__main__":
    try:
        main()
    except Stop as reason:
        sys.exit(f"ОСТАНОВКА: {reason}")
