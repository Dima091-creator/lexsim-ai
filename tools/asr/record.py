"""Диктофон для проверки: python -X utf8 tools/asr/record.py lit

Показывает вопрос, Enter начинает запись, второй Enter заканчивает. Файл сразу получает верное имя и формат.
Набор: lit, xorazm или ru. Готовые записи пропускаются, чтобы переписать одну: record.py lit lit_05.
"""
import sys

import numpy as np
import sounddevice as sd
import soundfile as sf

from manifest import read
from run import AUDIO, RATE


def capture():
    blocks = []
    with sd.InputStream(samplerate=RATE, channels=1, dtype="int16", callback=lambda data, *_: blocks.append(data.copy())):
        input("   идёт запись, Enter, когда договорите ")
    return np.concatenate(blocks)[:, 0]


def main():
    name, only = sys.argv[1], sys.argv[2:]
    for row in read():
        path = AUDIO / row["file"]
        if path.parent.name != name or (path.stem not in only if only else path.exists()):
            continue
        print(f"\n{path.stem}: {row['text'] or 'спросите своими словами на хорезмском, потом впишите сказанное в manifest.csv'}")
        while True:
            choice = input("   Enter начать, п пропустить, в выйти: ").strip().lower()
            if choice == "в":
                return
            if choice == "п":
                pcm = None
                break
            pcm = capture()
            peak = int(np.abs(pcm.astype(np.int32)).max())
            print(f"   {len(pcm) / RATE:.1f} с, громкость {peak / 327.68:.0f} %", "ТИХО, говорите ближе" if peak < 1500 else "ПЕРЕГРУЗ" if peak >= 32767 else "")
            if input("   Enter сохранить, з записать заново: ").strip().lower() != "з":
                break
        if pcm is None:
            continue
        path.parent.mkdir(parents=True, exist_ok=True)
        sf.write(path, pcm, RATE, subtype="PCM_16")


if __name__ == "__main__":
    main()
