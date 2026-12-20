"""Приведение текста к основам слов для поиска.

То же самое делает app/src/main/java/uz/lexsim/app/law/LawText.kt. Если меняется одно,
надо менять и другое: общие примеры лежат в tests/eval/norm_vectors.json.
Правила переноса с кириллицы взяты из lexnorm.py (LexSim 2.4).
"""
import re

SUP = str.maketrans("⁰¹²³⁴⁵⁶⁷⁸⁹", "0123456789")
CYR = {"а": "a", "б": "b", "в": "v", "г": "g", "д": "d", "ё": "yo", "ж": "j", "з": "z", "и": "i", "й": "y",
       "к": "k", "л": "l", "м": "m", "н": "n", "о": "o", "п": "p", "р": "r", "с": "s", "т": "t", "у": "u",
       "ф": "f", "х": "x", "ц": "s", "ч": "ch", "ш": "sh", "щ": "sh", "ъ": "", "ь": "", "ы": "i", "э": "e",
       "ю": "yu", "я": "ya", "ў": "o", "қ": "q", "ғ": "g", "ҳ": "h", "е": "e"}
VOWELS = set("аеёиоуўэюяaeiou")
APOSTROPHES = set("'‘’ʻʼ`´′")
STOP = set("""va bilan uchun qanday kerak qaysi nima haqida boyicha menga ayting mumkin bu yoki ham deb qilib
bir men siz ozbekiston respublikasi respublikasining togrisida togrisidagi modda moddasi ushbu kodeks qonun
agar esa emas bolsa boladi bolgan qilish lozim shart hamda shuningdek boshqa""".split())
STEM = 5


def norm(text):
    text = re.sub(r"([0-9])([⁰¹²³⁴⁵⁶⁷⁸⁹]+)", lambda m: m[1] + "s" + m[2].translate(SUP), text.lower())
    out, previous = [], " "
    for ch in text:
        if ch in APOSTROPHES:
            continue
        if ch == "е":
            out.append("ye" if not previous.isalpha() or previous in VOWELS else "e")
        else:
            out.append(CYR.get(ch, ch))
        previous = ch
    return re.sub(r"[^a-z0-9]+", " ", "".join(out)).strip()


def stems(text):
    return [word[:STEM] for word in norm(text).split() if len(word) > 1 and word not in STOP]
