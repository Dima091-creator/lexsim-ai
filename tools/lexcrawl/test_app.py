import sqlite3
import tempfile
import unittest
from pathlib import Path

import to_app
from net import DATA, Stop
from switch import Switch


class SwitchTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        root = Path(folder.name)
        self.asset, self.folder = root / "assets/law.db", root / "app"
        self.asset.parent.mkdir()
        self.folder.mkdir()
        self.asset.write_bytes(b"old base")
        self.switch = Switch(self.asset, self.folder)

    def test_there_and_back(self):
        (self.folder / "law_new.db").write_bytes(b"new base")
        self.assertEqual("old", self.switch.status())
        self.switch.new()
        self.assertEqual((b"new base", "new"), (self.asset.read_bytes(), self.switch.status()))
        self.switch.new()  # повтор ничего не портит
        self.switch.old()
        self.assertEqual((b"old base", "old"), (self.asset.read_bytes(), self.switch.status()))
        self.assertEqual(["law.db"], [path.name for path in self.asset.parent.iterdir()])

    def test_newer_build_keeps_the_first_backup(self):
        fresh = self.folder / "law_new.db"
        fresh.write_bytes(b"new base")
        self.switch.new()
        fresh.write_bytes(b"newer base")
        self.assertEqual("new", self.switch.status())
        self.switch.new()
        self.assertEqual(b"newer base", self.asset.read_bytes())
        self.switch.old()
        self.assertEqual(b"old base", self.asset.read_bytes())

    def test_refuses_without_touching_the_app(self):
        with self.assertRaises(Stop):
            self.switch.new()
        (self.folder / "law_new.db").write_bytes(b"new base")
        self.switch.new()
        self.asset.write_bytes(b"built by another program")
        for action in (self.switch.new, self.switch.old):
            with self.assertRaises(Stop):
                action()
        self.assertEqual(b"built by another program", self.asset.read_bytes())


@unittest.skipUnless((DATA / "lexsim_full.sqlite").exists() and to_app.OLD.exists(), "нужны собранная база и база приложения")
class ExportTest(unittest.TestCase):
    """Проба на десяти документах: формат и тексты должны совпасть с базой приложения."""

    def test_format_and_texts(self):
        with tempfile.TemporaryDirectory() as folder:
            target = Path(folder) / "law.db"
            result = to_app.export(DATA / "lexsim_full.sqlite", target, strict=False)
            self.assertEqual([], result["errors"])
            self.assertEqual([], result["lost_articles"])
            with_schema = "SELECT type,name,sql FROM sqlite_master ORDER BY name"
            new, old = sqlite3.connect(target), to_app.read_only(to_app.OLD)
            self.assertEqual(old.execute(with_schema).fetchall(), new.execute(with_schema).fetchall())
            names = "SELECT lex,kind,number,approved_by,short,short_ru,title_ru,url,articles FROM acts WHERE lex='-6257288'"
            self.assertEqual(old.execute(names).fetchone(), new.execute(names).fetchone())
            same = "SELECT number,heading,chapter,body,url FROM articles WHERE uid='lex:-104720:m99'"
            self.assertEqual(old.execute(same).fetchone(), new.execute(same).fetchone())
            new.close()

    def test_missing_article_stops_the_export(self):
        with tempfile.TemporaryDirectory() as folder:
            target = Path(folder) / "law.db"
            result = to_app.export(DATA / "lexsim_full.sqlite", target)
            self.assertTrue(result["errors"])
            self.assertFalse(target.exists())


if __name__ == "__main__":
    unittest.main()
