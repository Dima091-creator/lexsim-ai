"""Скачивает списки и страницы документов lex.uz в data/lexdb. Повторный запуск продолжает с места остановки.

Адрес для User-Agent владелец задаёт сам в переменной LEXCRAWL_CONTACT.

    python -X utf8 tools/lexcrawl/fetch.py test      # 10 документов и их повторная загрузка для сверки
    python -X utf8 tools/lexcrawl/fetch.py topics    # только списки уровня D по темам граждан, без документов
    python -X utf8 tools/lexcrawl/fetch.py list --name A --form 4131 --form 3964
    python -X utf8 tools/lexcrawl/fetch.py docs --name A

Ночная загрузка всех уровней подряд — в run.py.
"""
import argparse
import datetime
import hashlib
import html
import json
import re
import sys
import urllib.parse

from net import DATA, HERE, ROOT, SITE, Client, Lock, NotFound, Stop, user_agent

RAW = DATA / "raw"
MANIFEST = DATA / "manifest.jsonl"
DOCS = ROOT / "docs"
CONSTITUTION, CODE = 4131, 3964
# Трудовой, Гражданский (1 и 2), Семейный, Жилищный, Налоговый, Уголовный, Гражданский процессуальный, об адм. ответственности
TEST_CODES = [-6257288, -111189, -180552, -104720, -106136, -4674902, -111453, -3517337, -97664]
PRESIDENT, CABINET = 19123, 819
# Ветви классификатора отраслей lex.uz, где есть темы граждан. Лишние подветви отсеиваются потом, по списку.
BRANCHES = [6131, 6313, 6338, 6472, 6536, 6752, 6801, 7300, 7365, 7484, 7592, 7633]
ROW = re.compile(r'<tr class="dd-table__main-item">(.*?)</tr>', re.S)
# Рядом есть блоки …export__title-mobile и …export__title_search-mobile без числа, их не берём.
TOTAL = re.compile(r'class="refind__result-export__title[ "][^>]*>[^<\d]*(\d[\d\s]*)')
NOTHING = "refindHeader__notFound"
PAGER = re.compile(r'<a\b([^>]*)>(.*?)</a>', re.S)
SWITCH = re.compile(r"openUrl\('/\w+/docs/(-?\d+)'\)\" title=\"([^\"]+)\"")
EDITION = re.compile(r'lx_date_selected[^>]*>\s*(\d\d)\.(\d\d)\.(\d{4})(?: (\d+))?\s*<')


def now():
    return datetime.datetime.now().astimezone().isoformat(timespec="seconds")


def clean(markup):
    return re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", markup))).strip()


def parse_rows(page):
    rows = []
    for row in ROW.findall(page):
        link = re.search(r'<a class="lx_link ?" href="/\w+/docs/(-?\d+)"[^>]*>(.*?)</a>', row, re.S)
        status = re.search(r"status_code_(\w)", row)
        badge = re.search(r'badge-nine">(.*?)</span>', row, re.S)
        if link:
            rows.append(dict(lex_id=int(link[1]), title=clean(link[2]), status=status[1].upper() if status else "",
                             requisites=clean(badge[1]) if badge else ""))
    return rows


def postback(page, target):
    fields = {name: html.unescape(value) for name, value in
              re.findall(r'<input type="hidden" name="(__\w+)" id="\w+" value="([^"]*)"', page)}
    fields.update(__EVENTTARGET=target, __EVENTARGUMENT="")
    return fields


def counter(page):
    """Число найденных документов со страницы списка или None, если сайт его не показал."""
    total = TOTAL.search(page)
    return int(re.sub(r"\s", "", total[1])) if total else None


def next_target(page, number):
    """Цель для перехода на страницу number: кнопка с этим числом или «Следующая». None — дальше листать нечего."""
    following = None
    for attributes, label in PAGER.findall(page):
        target = re.search(r"__doPostBack\('([^']+)'", html.unescape(attributes))
        if target and "lbPaging" in target[1] and clean(label) == str(number):
            return target[1]
        if target and target[1].endswith("$LinkButton1"):
            following = target[1]
    return following


def read_list(client, query):
    """Проходит весь список. Каждая страница сохраняется в lists/html, чтобы сбой можно было разобрать без сети."""
    url = f"{SITE}/uz/search/nat?" + urllib.parse.urlencode(query)
    folder = DATA / "lists/html"
    folder.mkdir(parents=True, exist_ok=True)
    name = "_".join(f"{key}-{value}" for key, value in query.items())

    def load(number, form=None):
        page, _ = client.get(url, form)
        path = folder / f"{name}_p{number:03}.html"
        path.write_bytes(page.encode("utf-8"))
        return page, parse_rows(page), path

    number = 1
    page, rows, path = load(number)
    if NOTHING in page:
        return []
    if not rows:
        raise Stop(f"в списке нет ни строк, ни сообщения «не найдено», страница сохранена: {path}")
    total, found = counter(page), {row["lex_id"]: row for row in rows}
    while total is None or len(found) < total:
        target = next_target(page, number + 1)
        if target is None:
            break
        number, previous = number + 1, rows
        page, rows, path = load(number, postback(page, target))
        if not rows or rows == previous:
            break
        found.update((row["lex_id"], row) for row in rows)
    if total is None:
        print(f"  счётчика на странице нет, строк прочитано: {len(found)} ({path.name})", flush=True)
    elif len(found) < total:
        # Одиночные повторы бывают, если список изменился во время чтения. Большая нехватка — сбой листания.
        message = f"список неполный: {len(found)} из {total}, последняя страница {path}"
        if total - len(found) > total * 0.02:
            raise Stop(message)
        print("  ВНИМАНИЕ: " + message, flush=True)
    return list(found.values())


def load_manifest():
    seen = {}
    if MANIFEST.exists():
        for line in MANIFEST.read_text(encoding="utf-8").splitlines():
            entry = json.loads(line)
            if entry.get("file") is None or (DATA / entry["file"]).exists():
                seen[entry["lex_id"], entry["lang"]] = entry
    return seen


def languages(page):
    """Номера языковых версий из переключателя в шапке документа."""
    head = page[:page.index('id="divCont"')]
    codes = {"На русском": "ru", "In english": "en", "Ўзбекча": "uz_cyrl", "O'zbekcha": "uz"}
    return {codes[html.unescape(title)]: int(lex) for lex, title in SWITCH.findall(head)
            if html.unescape(title) in codes}


def edition_of(page):
    day = EDITION.search(page)
    return f"{day[3]}-{day[2]}-{day[1]}" + (f"_{day[4]}" if day[4] else "") if day else "single"


def complete(page):
    """Документ пришёл целиком. После </html> сайт дописывает скрипты, поэтому тег не последний."""
    start = page.find('id="divCont"')
    return start > 0 and page.find("</html>", start) > 0


class NotDocument(Exception):
    """Адрес открывается, но текста документа на странице нет."""


def fetch_document(client, lex_id, lang, page_id):
    """Качает только действующую редакцию: адрес без ONDATE."""
    url = f"{SITE}/{'ru' if lang == 'ru' else 'uz'}/docs/{page_id}"
    page, final = client.get(url)
    if not complete(page):
        page, final = client.get(url)
    if not complete(page):
        strange = DATA / "strange" / f"{lex_id}_{lang}.html"  # чтобы разобраться без нового запроса
        strange.parent.mkdir(exist_ok=True)
        strange.write_bytes(page.encode("utf-8"))
        raise NotDocument(f"вместо документа пришла другая страница: {url} → {final}")
    edition = edition_of(page)
    path = RAW / str(lex_id) / lang / f"{edition}.html"
    path.parent.mkdir(parents=True, exist_ok=True)
    temp = path.with_suffix(".part")
    temp.write_bytes(page.encode("utf-8"))
    temp.replace(path)
    return dict(lex_id=lex_id, lang=lang, page_id=page_id, url=url, edition=edition, fetched=now(),
                file=path.relative_to(DATA).as_posix(), bytes=path.stat().st_size,
                html_sha256=hashlib.sha256(page.encode("utf-8")).hexdigest(), languages=languages(page))


def remember(entry):
    with MANIFEST.open("a", encoding="utf-8") as out:
        out.write(json.dumps(entry, ensure_ascii=False) + "\n")


def save_list(client, name, forms, where=()):
    rows = []
    for form in forms or [None]:
        query = dict(lang=4, status="Y", **({"form_id": form} if form else {}))
        query.update(pair.split("=", 1) for pair in where)
        part = read_list(client, query)
        print(f"{query}: {len(part)}", flush=True)
        rows += [dict(row, form_id=form) for row in part]
    path = DATA / "lists" / f"{name}.json"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(dict(checked=now(), rows=rows), ensure_ascii=False, indent=1), encoding="utf-8")
    return rows


def deferred():
    """Документы, которых на сайте пока нет в виде текста: {номер: причина}. Проверка их показывает, но не останавливается."""
    return {int(lex_id): reason for lex_id, reason in json.loads((HERE / "deferred.json").read_text(encoding="utf-8")).items()}


def download(client, rows):
    """Качает недостающее. Возвращает [(номер, причина)] для документов, которых сайт не отдал."""
    seen, loaded, failed, in_a_row = load_manifest(), 0, [], 0
    for number, row in enumerate(rows, 1):
        lex_id = row["lex_id"]
        uz = seen.get((lex_id, "uz"))
        if not uz:
            try:
                uz = fetch_document(client, lex_id, "uz", lex_id)
            except (NotFound, NotDocument) as reason:
                # Один плохой документ не должен останавливать ночь, но несколько подряд похожи на блокировку.
                failed.append((lex_id, str(reason) or "нет на сайте"))
                in_a_row += 1
                if in_a_row >= 3:
                    raise Stop(f"три документа подряд не открылись, последний: {failed[-1]}")
                continue
            in_a_row = 0
            remember(uz)
            loaded += 1
        if (lex_id, "ru") not in seen:
            ru_id = uz["languages"].get("ru")
            try:
                if ru_id is None:
                    raise NotFound
                entry = fetch_document(client, lex_id, "ru", ru_id)
                loaded += 1
            except (NotFound, NotDocument):
                entry = dict(lex_id=lex_id, lang="ru", page_id=ru_id, file=None, fetched=now(), ru_missing=True)
            remember(entry)
        print(f"[{number}/{len(rows)}] {lex_id} {row['title'][:70]}", flush=True)
    print(f"Скачано страниц: {loaded}")
    return failed


def control_copies(client, rows):
    """Свежие копии для сверки: по одной на документ, языки чередуются."""
    seen, folder = load_manifest(), DATA / "check/A"
    folder.mkdir(parents=True, exist_ok=True)
    for number, row in enumerate(rows):
        lang = "ru" if number % 2 and seen[row["lex_id"], "ru"].get("file") else "uz"
        path = folder / f"{row['lex_id']}_{lang}.html"
        if not path.exists():
            page, _ = client.get(seen[row["lex_id"], lang]["url"])
            if not complete(page):
                raise Stop(f"копия для сверки пришла не целиком: {path.name}")
            path.write_bytes(page.encode("utf-8"))
        print(f"сверка [{number + 1}/{len(rows)}] {path.name}", flush=True)


def parse_tree(markup):
    """Узлы дерева классификатора: {номер: (уровень, название, родитель)}."""
    nodes, path = {}, []
    for level, node, label in re.findall(
            r'class="stm_item lvl_(\d+)" id="\w+?_(\d+)">.*?<label[^>]*>(.*?)</label>', markup, re.S):
        level, node = int(level), int(node)
        path = path[:level - 1]
        nodes[node] = (level, clean(label), path[-1] if path else None)
        path.append(node)
    return nodes


def save_topics(client):
    """Списки действующих нормативных актов Президента и Кабмина по подветвям классификатора."""
    folder = DATA / "lists/D"
    folder.mkdir(parents=True, exist_ok=True)
    tree_file = folder / "tree.json"
    if not tree_file.exists():
        page, _ = client.get(f"{SITE}/uz/ajax_methods_url?action=GetOkozTree&ucId=okoz_1")
        tree = parse_tree(page)
        if any(branch not in tree for branch in BRANCHES):
            raise Stop("дерево классификатора устроено иначе, чем ожидалось")
        tree_file.write_text(json.dumps(tree, ensure_ascii=False, indent=1), encoding="utf-8")
    tree = {int(node): value for node, value in json.loads(tree_file.read_text(encoding="utf-8")).items()}

    def rows(node, body):
        path = folder / f"{node}_{body}.json"
        if not path.exists():
            found = read_list(client, dict(lang=4, status="Y", nature=1, minor="N", body_id=body, okoz=node))
            path.write_text(json.dumps(found, ensure_ascii=False, indent=1), encoding="utf-8")
        return {row["lex_id"] for row in json.loads(path.read_text(encoding="utf-8"))}

    def walk(node, body):
        found, below = rows(node, body), [child for child, value in tree.items() if value[2] == node]
        if not found:  # узел без своих документов: либо пусто, либо сайт не включает подветви
            for child in below:
                found |= walk(child, body)
        return found

    for branch in BRANCHES:
        for child in [child for child, value in tree.items() if value[2] == branch]:
            sizes = [len(walk(child, body)) for body in (PRESIDENT, CABINET)]
            print(f"{child} {tree[branch][1][:30]} / {tree[child][1][:60]}: Президент {sizes[0]}, Кабмин {sizes[1]}", flush=True)
        # Счётчик самой ветви показывает, включает ли сайт подветви.
        page, _ = client.get(f"{SITE}/uz/search/nat?" + urllib.parse.urlencode(
            dict(lang=4, status="Y", nature=1, minor="N", body_id=CABINET, okoz=branch)))
        with (folder / "branches.jsonl").open("a", encoding="utf-8") as out:
            out.write(json.dumps(dict(branch=branch, cabinet_total=counter(page))) + "\n")


def main():
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("test", help="список уровня A и 10 документов теста")
    commands.add_parser("topics", help="списки уровня D по темам, без загрузки документов")
    listing = commands.add_parser("list")
    listing.add_argument("--name", required=True)
    listing.add_argument("--form", type=int, action="append")
    listing.add_argument("--where", action="append", default=[], help="например body_id=2328")
    docs = commands.add_parser("docs")
    docs.add_argument("--name", required=True)
    args = parser.parse_args()
    client = Client(user_agent())
    with Lock():
        try:
            if args.command == "list":
                save_list(client, args.name, args.form, args.where)
            elif args.command == "docs":
                download(client, json.loads((DATA / "lists" / f"{args.name}.json").read_text(encoding="utf-8"))["rows"])
            elif args.command == "topics":
                save_topics(client)
            else:
                rows = save_list(client, "A", [CONSTITUTION, CODE])
                test = [row for row in rows if row["form_id"] == CONSTITUTION or row["lex_id"] in TEST_CODES]
                if len(test) != 10:
                    raise Stop(f"для теста нужно 10 документов, в списке нашлось {len(test)}")
                download(client, test)
                control_copies(client, test)
        except Stop as reason:
            print(f"ОСТАНОВКА: {reason}")
            sys.exit(2)
        finally:
            print(f"Запросов: {client.requests}, ответ в среднем "
                  f"{sum(client.times) / max(1, len(client.times)):.2f} с, пауза {client.pause:.1f} с. "
                  + "; ".join(client.events))


if __name__ == "__main__":
    main()
