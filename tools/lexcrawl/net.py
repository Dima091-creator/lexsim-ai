"""Вежливый доступ к lex.uz: один поток, пауза, повторы, остановка при сопротивлении сайта."""
import gzip
import http.client
import http.cookiejar
import os
import statistics
import time
import urllib.error
import urllib.parse
import urllib.request
import zlib
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
DATA = ROOT / "data/lexdb"
SITE = "https://lex.uz"
CONTACT = "LEXCRAWL_CONTACT"
MIN_PAUSE = 2.0
MAX_PAUSE = 60.0
MAX_HOURS = 3.0
RETRIES = 3


class Stop(Exception):
    """Работу надо прекратить и сообщить владельцу."""


class TimeUp(Stop):
    """Вышло время части: это не сбой, работу можно продолжить."""


class NotFound(Exception):
    """Страницы нет на сайте."""


def user_agent():
    contact = os.environ.get(CONTACT, "").strip()
    if "@" not in contact:
        raise SystemExit(f"Не задана переменная {CONTACT} с адресом для User-Agent. Её задаёт владелец.")
    return f"LexSimResearch/0.1 (student project; {contact})"


class Client:
    def __init__(self, agent, pause=2.5, hours=MAX_HOURS, opener=None, sleep=time.sleep, clock=time.monotonic):
        self.agent = agent
        self.pause = max(MIN_PAUSE, pause)
        self.sleep, self.clock = sleep, clock
        self.deadline = clock() + min(MAX_HOURS, hours) * 3600
        self.opener = opener or urllib.request.build_opener(
            urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
        self.last_end = None
        self.times = []
        self.requests = 0
        self.slowdowns = 0
        self.events = []

    def _wait(self):
        if self.last_end is not None:
            rest = self.pause - (self.clock() - self.last_end)
            if rest > 0:
                self.sleep(rest)

    def _slow_down(self, why, wait=0.0):
        self.pause = min(MAX_PAUSE, max(self.pause * 2, wait))
        self.events.append(f"{why}: пауза {self.pause:.0f} с")

    def _watch_speed(self, seconds):
        """Если ответы стали заметно медленнее начальных, увеличивает паузу, затем останавливается."""
        self.times.append(seconds)
        if len(self.times) < 40 or len(self.times) % 20:
            return
        start, now = statistics.median(self.times[:20]), statistics.median(self.times[-20:])
        if now > max(3 * start, 3.0):
            self.slowdowns += 1
            if self.slowdowns >= 3:
                raise Stop(f"ответы замедлились: {start:.1f} с → {now:.1f} с")
            self._slow_down(f"ответы медленнее ({start:.1f} → {now:.1f} с)")

    def get(self, url, form=None):
        """Возвращает (текст страницы, итоговый адрес)."""
        body = urllib.parse.urlencode(form).encode() if form else None
        for attempt in range(RETRIES + 1):
            if self.clock() > self.deadline:
                raise TimeUp("вышло время этой части, запустите команду ещё раз")
            self._wait()
            started = self.clock()
            self.requests += 1
            try:
                request = urllib.request.Request(url, data=body, headers={
                    "User-Agent": self.agent, "Accept-Encoding": "gzip"})
                with self.opener.open(request, timeout=120) as reply:
                    raw = reply.read()
                    if reply.headers.get("Content-Encoding") == "gzip":
                        raw = gzip.decompress(raw)
                    final = reply.geturl()
                self.last_end = self.clock()
                self._watch_speed(self.last_end - started)
                return raw.decode("utf-8"), final
            except urllib.error.HTTPError as error:
                self.last_end = self.clock()
                if error.code in (404, 410):
                    raise NotFound(url)
                if error.code != 429 and error.code < 500:
                    raise Stop(f"сайт отказал: HTTP {error.code}, {url}")
                after = (error.headers.get("Retry-After") or "") if error.headers else ""
                wait = float(after) if after.isdigit() else 0.0
                if wait > MAX_PAUSE:
                    raise Stop(f"сайт просит подождать {wait:.0f} с")
                reason = f"HTTP {error.code}"
            except (OSError, EOFError, http.client.HTTPException, zlib.error) as error:
                self.last_end = self.clock()
                reason, wait = f"сеть: {error}", 0.0
            if attempt == RETRIES:
                raise Stop(f"{reason} после {RETRIES} повторов, {url}")
            self._slow_down(reason, wait)


class Lock:
    """Не даёт запустить две загрузки сразу."""

    def __init__(self, path=None):
        self.path = path or DATA / "crawl.lock"

    def __enter__(self):
        self.path.parent.mkdir(parents=True, exist_ok=True)
        try:
            os.close(os.open(self.path, os.O_CREAT | os.O_EXCL | os.O_WRONLY))
        except FileExistsError:
            raise SystemExit(f"Загрузка уже идёт. Если нет, удалите {self.path}")

    def __exit__(self, *_):
        self.path.unlink(missing_ok=True)
