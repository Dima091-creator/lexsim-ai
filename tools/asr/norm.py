"""Единая нормализация эталона и ответа модели. Одинакова для всех кандидатов.

Числа пишутся словами: «3» и «uch» считаются одним и тем же. «161-modda» читается как порядковое число.
"""
import re
import unicodedata

APOSTROPHES = dict.fromkeys(map(ord, "‘’ʻʼʽ`´′＇"), "'")
CYRILLIC = dict(zip("абвгдёжзийклмнопрстуфхчшщыьэюяўқғҳъ", (
    "a b v g d yo j z i y k l m n o p r s t u f x ch sh sh i _ e yu ya o' q g' h '").replace("_", "").split(" ")))
VOWELS = "аеёиоуўэюя"

UZ = ("nol bir ikki uch to'rt besh olti yetti sakkiz to'qqiz".split(),
      "_ o'n yigirma o'ttiz qirq ellik oltmish yetmish sakson to'qson".split())
RU = ("ноль один два три четыре пять шесть семь восемь девять десять одиннадцать двенадцать тринадцать четырнадцать "
      "пятнадцать шестнадцать семнадцать восемнадцать девятнадцать".split(),
      "_ _ двадцать тридцать сорок пятьдесят шестьдесят семьдесят восемьдесят девяносто".split(),
      "_ сто двести триста четыреста пятьсот шестьсот семьсот восемьсот девятьсот".split())


def latin(text):
    """Кириллица в латиницу по официальной таблице: е и ц зависят от места в слове."""
    out, previous = [], ""
    for char in text:
        if char == "е":
            out.append("e" if previous.isalpha() and previous not in VOWELS + "ъь" else "ye")
        elif char == "ц":
            out.append("ts" if previous and previous in VOWELS else "s")
        else:
            out.append(CYRILLIC.get(char, char))
        previous = char
    return "".join(out)


def uzbek_number(n):
    if n == 0:
        return UZ[0][0]
    words = []
    for size, name in ((10**9, "milliard"), (10**6, "million"), (1000, "ming"), (100, "yuz")):
        if n >= size:
            words += [uzbek_number(n // size), name]
            n %= size
    if n >= 10:
        words.append(UZ[1][n // 10])
    if n % 10:
        words.append(UZ[0][n % 10])
    return " ".join(words)


def plural(n, one, few, many):
    if n % 100 in range(11, 15) or n % 10 in (0, 5, 6, 7, 8, 9):
        return many
    return one if n % 10 == 1 else few


def russian_number(n):
    if n == 0:
        return RU[0][0]
    words = []
    for size, forms in ((10**9, ("миллиард", "миллиарда", "миллиардов")), (10**6, ("миллион", "миллиона", "миллионов")),
                        (1000, ("тысяча", "тысячи", "тысяч"))):
        if n >= size:
            count = russian_number(n // size)
            if size == 1000:
                count = re.sub("один$", "одна", re.sub("два$", "две", count))
            words += [count, plural(n // size, *forms)]
            n %= size
    if n >= 100:
        words.append(RU[2][n // 100])
        n %= 100
    if n >= 20:
        words.append(RU[1][n // 10])
        n %= 10
    if n:
        words.append(RU[0][n])
    return " ".join(words)


def numbers(text, lang):
    text = re.sub(r"(?<!\d)(\d{1,3})((?:[ \u00a0,.]\d{3})+)(?!\d)", lambda m: m[1] + re.sub(r"\D", "", m[2]), text)
    text = re.sub(r"(\d)\s*%", r"\1 foiz" if lang == "uz" else r"\1 процентов", text)
    if lang == "ru":
        return re.sub(r"\d{1,12}", lambda m: f" {russian_number(int(m[0]))} ", text)

    def ordinal(match):
        word = uzbek_number(int(match[1]))
        return word + ("nchi " if word[-1] in "aeiou" else "inchi ")

    text = re.sub(r"(?<![\d-])(\d{1,12})\s?-\s?(?=[a-z])", ordinal, text)
    return re.sub(r"\d{1,12}", lambda m: " " + uzbek_number(int(m[0])), text)


def normalize(text, lang):
    text = unicodedata.normalize("NFC", text).lower().translate(APOSTROPHES)
    if lang == "uz":
        text = latin(text)
    else:
        text = text.replace("ё", "е")
    text = numbers(text, lang)
    text = re.sub(r"(?<!\w)'|'(?!\w)", lambda m: "'" if m.start() and text[m.start() - 1] in "og" else " ", text)
    text = "".join(c if c == "'" or unicodedata.category(c)[0] in "LMN" else " " for c in text)
    return " ".join(text.split())


def script(text):
    cyrillic = sum("\u0400" <= c <= "\u04ff" for c in text)
    others = sum(c.isalpha() for c in text) - cyrillic
    if not cyrillic and not others:
        return "пусто"
    return "смесь" if cyrillic and others else "кириллица" if cyrillic else "латиница"
