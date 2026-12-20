# LexSim AI

Android-приложение, которое простыми словами объясняет людям их права в Узбекистане. Голосовой помощник — Мадина. Языки: узбекский (латиница) и русский.

Сейчас готовы экраны на демо-данных (Этап 1) и голос (Этап 2): вопрос голосом превращается в текст, ответ звучит. Базы законов и ответов ИИ ещё нет. Голос на устройстве ещё не проверен, список проверок: [CHECKLIST_STAGE_2.md](docs/CHECKLIST_STAGE_2.md).

## Сборка

Нужны JDK 17 и Android SDK с `platforms;android-36` и `build-tools;36.0.0`.

1. В корне создайте `local.properties` со строкой `sdk.dir=<путь к Android SDK>`. На рабочем компьютере файл уже есть.
2. В PowerShell:

```powershell
cd "E:\Ai Projects\LexSim"
.\gradlew.bat assembleDebug
```

APK появится в `app\build\outputs\apk\debug\app-debug.apk`.

## Проверки

```powershell
.\gradlew.bat lintDebug testDebugUnitTest
```

Тесты заодно сохраняют снимки всех экранов в `app\build\screens`.

## Папки

| Папка | Что внутри |
|---|---|
| `app` | Приложение: Kotlin, Jetpack Compose |
| `voicecore` | Голосовое ядро из Sofi: Java, модели речи в `src/main/assets` (247 МБ) |
| `supabase` | База и серверные функции (Этап 3) |
| `tools/import` | Загрузка законов в базу (Этап 3) |
| `tests/eval` | Проверка качества ответов (Этап 5) |
| `design` | Эскизы |
| `docs` | [ТЗ](docs/BRIEF.md), [состояние](docs/PROJECT_STATE.md), [архитектура](docs/ARCHITECTURE.md), [голоса](docs/VOICES.md), [карта ядра Sofi](docs/SOFI_CORE_MAP.md) |

## Ключи

Ключи и пароли хранятся только в `.env` и `local.properties`. Оба файла в `.gitignore`.

Иконки: [Lucide](https://lucide.dev), лицензия ISC, часть иконок из Feather под MIT. Текст лицензии: [docs/licenses/lucide.txt](docs/licenses/lucide.txt). Голосовые библиотеки и модели: [docs/licenses/voice.md](docs/licenses/voice.md).
