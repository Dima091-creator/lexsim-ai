"""Прогон одного кандидата по всем записям.

    $py = "tools\\asr\\.venv\\Scripts\\python.exe"
    & $py -B -X utf8 tools\\asr\\run.py check              проверить записи, ничего не распознавая
    & $py -B -X utf8 tools\\asr\\run.py zipformer-uz       распознать офлайн
    & $py -B -X utf8 tools\\asr\\run.py groq-large --cloud отправить записи в Groq
    & $py -B -X utf8 tools\\asr\\run.py elevenlabs --cloud отправить записи в ElevenLabs (ключ ELEVENLABS_API_KEY)

Ответ пишется в data/asr_test/results/<кандидат>.jsonl. Готовые записи повторно не распознаются.
Sofi и Sofi-UZ только читаются.
"""
import argparse
import hashlib
import json
import subprocess
import sys
import sqlite3
import time
from pathlib import Path

import numpy as np
import soundfile as sf

from manifest import ROOT, read

AUDIO = ROOT / "data/asr_test"
RESULTS = AUDIO / "results"
MODELS = ROOT / "voicecore/src/main/assets"
SOFI = ROOT.parent / "Sofi/work"
STUDIO = ROOT.parent / "Sofi-UZ"
RATE = 16_000
BLOCK = RATE // 10
TAIL = RATE * 640 // 1000  # как FINAL_PADDING в UzbekEngine

GROQ = {"groq-turbo": ("whisper-large-v3-turbo", False), "groq-turbo-hint": ("whisper-large-v3-turbo", True),
        "groq-large": ("whisper-large-v3", False), "groq-large-hint": ("whisper-large-v3", True)}
WHISPER = {"navai-base": "whisper-base-uzbek", "navai-small": "whisper-small-uzbek", "xorazm-turbo": "xorazm-whisper-turbo"}
ELEVEN = {"elevenlabs": False, "elevenlabs-hint": True}  # Scribe v3; с подсказкой — те же слова, что у Zipformer
ELEVEN_LANG = {"uz": "uzb", "ru": "rus"}
OFFLINE = ("zipformer-uz", "vosk-uz", "vosk-ru", "zipformer-ru")
PAUSE = 6.5  # у Groq не больше 10 запросов в минуту


def items():
    """Записи владельца и, только для чтения, записи из Sofi-UZ."""
    for row in read():
        name = Path(row["file"]).stem
        yield dict(id=name, set=Path(row["file"]).parts[0], lang=row["lang"], text=row["text"].strip(), path=AUDIO / row["file"], uids=row["uids"].split())
    library = STUDIO / "studio-data/library.sqlite3"
    if library.exists():
        base = sqlite3.connect(library.as_uri() + "?mode=ro&immutable=1", uri=True)
        for name, text, file in base.execute("SELECT id,ref,file FROM recordings WHERE parent_id IS NULL ORDER BY created"):
            yield dict(id=name, set="sofi-uz", lang="uz", text=text, path=STUDIO / "studio-data" / file, uids=[])


def load(path):
    with sf.SoundFile(path) as sound:
        if (sound.samplerate, sound.channels, sound.subtype) != (RATE, 1, "PCM_16"):
            raise ValueError(f"нужен WAV 16 кГц, моно, 16 бит, а тут {sound.samplerate} Гц, каналов {sound.channels}, {sound.subtype}")
        return sound.read(dtype="int16")


def hint():
    """Та же подсказка, что отправляет приложение."""
    import re
    code = (ROOT / "voicecore/src/main/java/uz/lexsim/voicecore/VoiceConfig.java").read_text(encoding="utf-8")
    words = re.findall(r'"([^"]+)"', code.split("HOTWORDS_UZ = List.of(")[1].split(");")[0])
    start = "".join(re.findall(r'"([^"]*)"', code.split("case UZ ->")[1].split("String.join")[0]))
    return words, start + ", ".join(words) + "."


# Каждый движок возвращает функцию: звук int16 -> (текст, секунды ожидания после конца речи, секунды счёта).

def zipformer_uz():
    import sherpa_onnx
    folder = MODELS / "uz-zipformer"
    vocabulary = RESULTS / "bpe.vocab"
    lines = [line.rsplit(" ", 1) for line in (folder / "tokens.txt").read_text(encoding="utf-8").splitlines() if " " in line]
    vocabulary.write_text("".join(f"{piece} {0 if piece.startswith('<') else -int(number)}\n" for piece, number in lines), encoding="utf-8", newline="\n")
    model = sherpa_onnx.OnlineRecognizer.from_transducer(
        tokens=str(folder / "tokens.txt"), encoder=str(folder / "encoder.onnx"), decoder=str(folder / "decoder.onnx"),
        joiner=str(folder / "joiner.onnx"), num_threads=2, sample_rate=RATE, feature_dim=80, model_type="zipformer2",
        decoding_method="modified_beam_search", max_active_paths=4, hotwords_score=1.5, modeling_unit="bpe", bpe_vocab=str(vocabulary))
    hotwords = "/".join(hint()[0])

    def recognize(pcm):
        stream, samples = model.create_stream(hotwords=hotwords), pcm.astype(np.float32) / 32768
        begin = time.perf_counter()
        for start in range(0, len(samples), BLOCK):
            stream.accept_waveform(RATE, samples[start:start + BLOCK])
            while model.is_ready(stream):
                model.decode_stream(stream)
        end = time.perf_counter()
        stream.accept_waveform(RATE, np.zeros(TAIL, np.float32))
        stream.input_finished()
        while model.is_ready(stream):
            model.decode_stream(stream)
        done = time.perf_counter()
        return model.get_result(stream), done - end, done - begin
    return recognize


def vosk(folder):
    from vosk import KaldiRecognizer, Model, SetLogLevel
    SetLogLevel(-1)
    model = Model(str(folder))

    def recognize(pcm):
        recognizer, parts = KaldiRecognizer(model, RATE), []
        begin = time.perf_counter()
        for start in range(0, len(pcm), BLOCK):
            if recognizer.AcceptWaveform(pcm[start:start + BLOCK].tobytes()):
                parts.append(json.loads(recognizer.Result())["text"])
        end = time.perf_counter()
        parts.append(json.loads(recognizer.FinalResult())["text"])
        done = time.perf_counter()
        return " ".join(filter(None, parts)), done - end, done - begin
    return recognize


def zipformer_ru():
    import sherpa_onnx
    folder = MODELS / "ru-zipformer"
    model = sherpa_onnx.OfflineRecognizer.from_transducer(
        tokens=str(folder / "tokens.txt"), encoder=str(folder / "encoder.int8.onnx"), decoder=str(folder / "decoder.onnx"),
        joiner=str(folder / "joiner.int8.onnx"), num_threads=2, sample_rate=RATE, feature_dim=80, model_type="transducer")

    def recognize(pcm):
        begin = time.perf_counter()
        stream = model.create_stream()
        stream.accept_waveform(RATE, pcm.astype(np.float32) / 32768)
        model.decode_stream(stream)
        spent = time.perf_counter() - begin
        return stream.result.text, spent, spent
    return recognize


def whisper(name):
    """Модели Sofi-UZ. Настройки как в benchmark_worker.py. Работает в окружении Sofi-UZ."""
    import torch
    from transformers import WhisperFeatureExtractor, WhisperForConditionalGeneration, WhisperProcessor, WhisperTokenizerFast
    folder = next(path for path in (STUDIO / "models" / WHISPER[name]).iterdir() if path.is_dir())
    if name == "xorazm-turbo":
        config = json.loads((folder / "processor_config.json").read_text(encoding="utf-8"))
        processor = WhisperProcessor(WhisperFeatureExtractor(**config["feature_extractor"]),
                                     WhisperTokenizerFast.from_pretrained(folder, local_files_only=True, extra_special_tokens={}))
    else:
        processor = WhisperProcessor.from_pretrained(folder, local_files_only=True)
    kind = (torch.device("cuda"), torch.float16) if torch.cuda.is_available() else (torch.device("cpu"), torch.float32)
    model = WhisperForConditionalGeneration.from_pretrained(folder, local_files_only=True, use_safetensors=True, dtype=kind[1]).to(kind[0]).eval()

    @torch.inference_mode()
    def recognize(pcm):
        begin = time.perf_counter()
        features = processor.feature_extractor(pcm.astype(np.float32) / 32768, sampling_rate=RATE, return_tensors="pt",
                                               return_attention_mask=True, padding="max_length", truncation=True)
        ids = model.generate(input_features=features.input_features.to(*kind), attention_mask=features.attention_mask.to(kind[0]),
                             language="uzbek", task="transcribe", num_beams=1, do_sample=False, return_timestamps=False)
        text = processor.batch_decode(ids.cpu(), skip_special_tokens=True)[0].strip()
        spent = time.perf_counter() - begin
        return text, spent, spent
    recognize(np.zeros(RATE, np.int16))  # прогрев, в замер не входит
    return recognize


def key(name):
    """Ключ из local.properties. Резервный ключ Groq и ключ для защиты сюда не передаются."""
    for line in (ROOT / "local.properties").read_text(encoding="utf-8").splitlines():
        if line.startswith(name + "=") and line.split("=", 1)[1].strip():
            return line.split("=", 1)[1].strip()
    raise SystemExit(f"в local.properties нет {name}")


def groq_key():
    return key("GROQ_API_KEY")


def groq_call(session, model, pcm, lang, prompt=""):
    import io
    sound = io.BytesIO()
    sf.write(sound, pcm, RATE, format="WAV", subtype="PCM_16")
    data = dict(model=model, language=lang, response_format="verbose_json", temperature="0")
    if prompt:
        data["prompt"] = prompt
    begin = time.perf_counter()
    reply = session.post("https://api.groq.com/openai/v1/audio/transcriptions", data=data,
                         files={"file": ("question.wav", sound.getvalue(), "audio/wav")}, timeout=60)
    spent = time.perf_counter() - begin
    limits = {key: value for key, value in reply.headers.items() if "ratelimit" in key.lower() or key.lower() == "retry-after"}
    if reply.status_code != 200:
        raise SystemExit(f"Groq ответил {reply.status_code}, лимиты: {limits}. Готовые записи сохранены, прогон можно продолжить позже.")
    return reply.json(), spent, limits


def groq_session():
    import requests
    session = requests.Session()
    session.headers["Authorization"] = "Bearer " + groq_key()
    return session


def groq(name):
    model, hinted = GROQ[name]
    session = groq_session()

    def recognize(pcm, lang):
        answer, spent, _ = groq_call(session, model, pcm, lang, hint()[1] if hinted and lang == "uz" else "")
        time.sleep(PAUSE)
        return answer.get("text", "").strip(), spent, spent
    return recognize


def eleven_form(pcm, lang, hinted):
    """Поля запроса к ElevenLabs: звук как есть, 16 кГц, 16 бит, моно, без заголовка WAV."""
    fields = [("model_id", "scribe_v3"), ("language_code", ELEVEN_LANG[lang]), ("tag_audio_events", "false"),
              ("file_format", "pcm_s16le_16")]
    if hinted and lang == "uz":
        fields += [("keyterms", word) for word in hint()[0]]
    return fields, {"file": ("question.pcm", pcm.astype("<i2").tobytes(), "application/octet-stream")}


def eleven(name, session=None):
    import requests
    if session is None:
        session = requests.Session()
        session.headers["xi-api-key"] = key("ELEVENLABS_API_KEY")

    def recognize(pcm, lang):
        data, files = eleven_form(pcm, lang, ELEVEN[name])
        begin = time.perf_counter()
        reply = session.post("https://api.elevenlabs.io/v1/speech-to-text", data=data, files=files, timeout=60)
        spent = time.perf_counter() - begin
        if reply.status_code != 200:
            raise SystemExit(f"ElevenLabs ответил {reply.status_code}: {reply.text[:300]}. Готовые записи сохранены.")
        return reply.json().get("text", "").strip(), spent, spent
    return recognize


def check():
    bad = 0
    for item in items():
        if not item["path"].exists():
            print("нет записи     ", item["id"])
            continue
        try:
            pcm = load(item["path"])
        except (ValueError, RuntimeError) as problem:
            bad += 1
            print("ОШИБКА         ", item["id"], problem)
            continue
        peak = int(np.abs(pcm.astype(np.int32)).max())
        notes = ["тихо"] * (peak < 1500) + ["перегруз"] * (peak >= 32767) + ["длиннее 30 с"] * (len(pcm) > 30 * RATE) + ["нет эталона"] * (not item["text"])
        print("готово         ", item["id"], f"{len(pcm) / RATE:.1f} с", ", ".join(notes))
    raise SystemExit(bad > 0)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("candidate", choices=["check", *OFFLINE, *WHISPER, *GROQ, *ELEVEN])
    parser.add_argument("--cloud", action="store_true", help="разрешить отправку записей в облако")
    args = parser.parse_args()
    name = args.candidate
    if name == "check":
        check()
    cloud = name in GROQ or name in ELEVEN
    if cloud and not args.cloud:
        raise SystemExit("Этот вариант отправляет голос в облако. Нужно согласие владельца и ключ --cloud.")
    if name in WHISPER and Path(sys.prefix).parent != STUDIO:
        raise SystemExit(subprocess.run([STUDIO / ".venv/Scripts/python.exe", "-B", "-X", "utf8", __file__, name]).returncode)

    lang = {"vosk-ru": ["ru"], "zipformer-ru": ["ru"]}.get(name, ["uz", "ru"] if (name in GROQ and not GROQ[name][1]) or name == "elevenlabs" else ["uz"])
    RESULTS.mkdir(parents=True, exist_ok=True)
    out = RESULTS / f"{name}.jsonl"
    ready = {(row["id"], row["sha"]) for row in map(json.loads, out.read_text(encoding="utf-8").splitlines())} if out.exists() else set()
    todo = []
    for item in items():
        if item["lang"] in lang and item["path"].exists():
            item["sha"] = hashlib.sha256(item["path"].read_bytes()).hexdigest()
            if (item["id"], item["sha"]) not in ready:
                todo.append((item, load(item["path"])))
    if not todo:
        raise SystemExit("новых записей нет")
    engine = (groq(name) if name in GROQ else eleven(name) if name in ELEVEN else whisper(name) if name in WHISPER else zipformer_uz() if name == "zipformer-uz"
              else zipformer_ru() if name == "zipformer-ru" else vosk(SOFI / "on-device-uz/vosk-model-small-uz-0.22") if name == "vosk-uz"
              else vosk(MODELS / "vosk-model-small-ru-0.22"))
    with out.open("a", encoding="utf-8") as results:
        for item, pcm in todo:
            text, wait, spent = engine(pcm, item["lang"]) if cloud else engine(pcm)
            row = dict(id=item["id"], sha=item["sha"], text=text, wait_s=round(wait, 3), compute_s=round(spent, 3), audio_s=round(len(pcm) / RATE, 2))
            results.write(json.dumps(row, ensure_ascii=False) + "\n")
            results.flush()
            print(item["id"], f"{wait:.2f} с", text)


if __name__ == "__main__":
    main()
