# Узбекская речь: сравнение распознавания

21.12.2026. Записи: ваш голос, 20 узбекских вопросов (`lit`) и 5 русских (`ru`). Отдельно 11 записей из Sofi-UZ. Хорезмских записей пока нет. Подготовка и правила замера: [ASR_PREP.md](ASR_PREP.md).

## Итог

| Вариант | Ошибки в словах, ваш узбекский | Поиск нашёл статью среди 30 | Где работает |
|---|---:|---:|---|
| Идеальный текст (эталон) | 0 % | 18 из 20 | — |
| NavAI Whisper Small | **15 %** | 16 из 20 | проверен только на ПК |
| NavAI Whisper Base | 19 % | 16 из 20 | проверен только на ПК |
| **Zipformer UZ** | **24 %** | **14 из 20** | **в приложении, офлайн** |
| Vosk UZ | 39 % | 14 из 20 | офлайн |
| Xorazm Whisper Turbo | 52 % | 14 из 20 | проверен только на ПК |
| **Groq Whisper large-v3 с подсказкой, как было** | **82 %** | **12 из 20** | облако |
| Groq Whisper large-v3 без подсказки | 95 % | 6 из 20 | облако |
| Groq Whisper turbo с подсказкой | 99 % | 11 из 20 | облако |
| Groq Whisper turbo без подсказки | 103 % | 7 из 20 | облако |

Поиск здесь работает без нейросети, на прежней базе. На новой результаты те же, кроме эталона (17) и Groq large без подсказки (5).

**По-русски** Zipformer RU и Groq large ошибаются одинаково, 8 %, все 5 вопросов находят. Zipformer отвечает быстрее: 0,12 с против 0,62 с.

## Выводы

1. **Узбекский ломал Groq Whisper.** Даже лучший облачный вариант ошибается в 82 % слов. Больше 100 % получается, когда модель добавляет лишние слова. Пример: на записи Sofi-UZ «Uchrashuv boshlanishidan avval xabar bering» Whisper вернул «Uyda, ishda, boʻladi? Uyda, ishda, boʻladi?», то есть повторил свою подсказку. Без подсказки он чаще уходит в кириллицу и чужие языки.
2. **Офлайн-модели на вашем голосе в 3–5 раз точнее.** Zipformer с 24 % ошибок приводит поиск к верной статье в 14 вопросах из 20, Groq в 12.
3. **NavAI Small и Base ещё лучше**: 15 и 19 %, поиск 16 из 20. Это почти потолок: с идеальным текстом 18 из 20.
4. **Xorazm Turbo на литературном узбекском слаб**, 52 %: он пишет диалектные формы. Его место — хорезмский набор, которого пока нет.
5. **Записи Sofi-UZ** — короткие команды, хорезмские фразы и смешанная речь с русскими словами. На них ошибаются все, от 49 % (NavAI Small) до 109 % (Groq). Офлайн-модели и там впереди облака.
6. Часть ошибок — расхождение с эталоном, а не модели. В `ru_01` вы сказали «какая-то компенсация», в `ru_05` — «свои деньги», в `lit_19` повторили слово. Все модели услышали одинаково. Эталоны я не менял, чтобы не подгонять результат.

### Время ответа

Время на ПК от конца записи до текста:

| Вариант | Медиана | На Pad 6 |
|---|---:|---|
| Zipformer UZ | 0,03 с | Около 0,16 с: замер Sofi на коротких командах. Для вопросов LexSim НЕ ПРОВЕРЕНО |
| NavAI Base | 0,28 с, видеокарта | Около 0,8 с с загрузкой модели (замер Sofi, whisper.cpp). Для вопросов 5–14 с НЕ ПРОВЕРЕНО |
| NavAI Small | 0,52 с, видеокарта | Около 2,4 с (замер Sofi). НЕ ПРОВЕРЕНО |
| Groq Whisper | 0,7–0,9 с, P95 до 1,5 с | Плюс сеть планшета |

Во всех вариантах приложение ещё ждёт паузу 1,8 с, чтобы понять, что вы договорили.

## Совет: Zipformer UZ сейчас, NavAI Base следующим шагом

**Сейчас — Zipformer UZ.** Он уже в коде приложения и работает без интернета и лимитов. Узбекский текст не уходит ни в Groq, ни к корректору Codex, поэтому лимит gpt-oss и ключ для защиты на диктовку не тратятся. Ошибок в 3,5 раза меньше, чем у нынешнего Whisper. Код менять не пришлось: в полной сборке приложение само выбирает Zipformer для узбекского, а русский по-прежнему распознаёт Groq с офлайн-запасом.

**Следующим шагом — NavAI Base.** Он точнее (19 % против 24 %), по лицензии Apache 2.0 его можно брать в выпуск. Но в приложение его надо встроить: формат ONNX для sherpa-onnx, который уже есть в приложении, или whisper.cpp. И проверить время на Pad 6 на длинных вопросах. NavAI Small точнее всех, но на Pad 6, по замеру Sofi, медленнее раза в три. Оба проверены только на ПК.

Облако для узбекского не нужно, пока нет хорезмских записей. Если на них офлайн-модели провалятся, следующий кандидат — ElevenLabs или дообучение (раздел 8 задания).

## APK с Zipformer UZ

Собран по вашему указанию 21.12 в 10:12. Установлен на Pad 6 в 10:19 поверх прежней версии, SHA-256 на планшете совпал, приложение запустилось без сбоев. Распознавание на планшете НЕ ПРОВЕРЕНО.

| | |
|---|---|
| Файл | `release/LexSim-zipformer-uz-20261221.apk`, 462,5 МБ |
| SHA-256 | `fc72a817850aba0029928f41cff1c2ed8a8b53b426e0aefcc98cd31380235a8e` |
| Сборка | `gradlew assembleDebug -PofflineSpeech=true`, отладочная подпись, versionCode 1, versionName 0.1.0 |
| Внутри | Zipformer UZ и RU, Vosk RU, sherpa-onnx, узбекский голос Мадины. Флаг `OFFLINE_SPEECH = true` |
| База | **Новая**, 89 актов. Её поставила в приложение другая сессия в 09:12 через `switch.py`, прежняя сохранена в `data/lexdb/app/law_old_7e4c516d9626.db` |
| Автотесты | 111 прошли, 0 провалов, 2 пропущены (живые запросы к Groq) |
| Код приложения | Не менялся |

До установки на планшете стояла лёгкая сборка другой сессии от 09:17 (SHA-256 начинается с `897928b4`). Её я сохранил: `release/LexSim-lite-20261221-0917-897928b4.apk`.

- На планшете распознавание и скорость НЕ ПРОВЕРЕНЫ.
- APK тяжёлый, потому что внутри модели для двух архитектур процессора и русские модели. Облегчить можно отдельной задачей.
- Внутри по-прежнему открытым текстом все ключи Groq, включая ключ для защиты. Не передавайте файл никому.

Установка, когда решите (планшет подключён по USB):

```powershell
& 'C:\Program Files (x86)\Android\android-sdk\platform-tools\adb.exe' install -r 'E:\Ai Projects\LexSim\release\LexSim-zipformer-uz-20261221.apk'
```

Подпись та же отладочная, поэтому ставится поверх прежней версии с сохранением данных. Это НЕ ПРОВЕРЕНО.

## Расход Groq

Обычным ключом `GROQ_API_KEY` отправлено 134 запроса: по 36 на варианты без подсказки (31 узбекская и 5 русских записей) и по 31 на варианты с подсказкой. Лимит не кончился. Ключ для защиты, резервный ключ, gpt-oss, ElevenLabs и корректор не использовались.

## Качество и время по наборам

Ошибки в словах и буквах после одной общей нормализации, числа словами. Время на ПК, от конца записи до текста.

### ваш голос, узбекский

| Вариант | Записей | Ошибки в словах | Ошибки в буквах | Письменность | Медиана, с | P95, с |
|---|---:|---:|---:|---|---:|---:|
| navai-small | 20 | **15.1%** | 4.4% | латиница 20 | 0.52 | 0.67 |
| navai-base | 20 | **19.3%** | 6.6% | латиница 20 | 0.28 | 0.38 |
| zipformer-uz | 20 | **24.0%** | 8.6% | латиница 20 | 0.03 | 0.04 |
| vosk-uz | 20 | **38.5%** | 14.6% | латиница 20 | 0.02 | 0.04 |
| xorazm-turbo | 20 | **51.6%** | 13.6% | латиница 20 | 0.45 | 0.59 |
| groq-large-hint | 20 | **82.3%** | 24.3% | латиница 20 | 0.85 | 1.48 |
| groq-large | 20 | **95.3%** | 27.1% | латиница 17, смесь 2, кириллица 1 | 0.68 | 1.34 |
| groq-turbo-hint | 20 | **99.0%** | 32.0% | латиница 20 | 0.72 | 1.36 |
| groq-turbo | 20 | **102.6%** | 36.5% | латиница 14, кириллица 5, смесь 1 | 0.73 | 1.48 |

### ваш голос, русский

| Вариант | Записей | Ошибки в словах | Ошибки в буквах | Письменность | Медиана, с | P95, с |
|---|---:|---:|---:|---|---:|---:|
| groq-large | 5 | **7.7%** | 4.2% | кириллица 5 | 0.62 | 0.66 |
| zipformer-ru | 5 | **7.7%** | 4.2% | кириллица 5 | 0.12 | 0.21 |
| groq-turbo | 5 | **9.6%** | 4.6% | кириллица 5 | 0.57 | 0.85 |
| vosk-ru | 5 | **36.5%** | 11.4% | кириллица 5 | 0.03 | 0.03 |

### Sofi-UZ, 11 записей

| Вариант | Записей | Ошибки в словах | Ошибки в буквах | Письменность | Медиана, с | P95, с |
|---|---:|---:|---:|---|---:|---:|
| navai-small | 11 | **49.1%** | 23.3% | латиница 11 | 0.29 | 0.42 |
| navai-base | 11 | **52.6%** | 24.5% | латиница 11 | 0.16 | 0.18 |
| vosk-uz | 11 | **56.1%** | 28.7% | латиница 11 | 0.03 | 0.06 |
| zipformer-uz | 11 | **57.9%** | 23.0% | латиница 11 | 0.03 | 0.03 |
| xorazm-turbo | 11 | **82.5%** | 29.2% | латиница 11 | 0.32 | 0.38 |
| groq-large | 11 | **103.5%** | 39.1% | латиница 10, кириллица 1 | 0.47 | 0.53 |
| groq-large-hint | 11 | **103.5%** | 45.8% | латиница 11 | 0.50 | 0.66 |
| groq-turbo | 11 | **105.3%** | 44.8% | латиница 10, смесь 1 | 0.35 | 0.97 |
| groq-turbo-hint | 11 | **108.8%** | 46.8% | латиница 11 | 0.46 | 0.65 |

## Поиск приложения по распознанному тексту, без нейросети

| Вариант | Набор | Первое место | Среди 6 | Среди 30, прежняя база | Первое место | Среди 6 | Среди 30, новая база |
|---|---|---:|---:|---:|---:|---:|---:|
| эталон | lit | 9 | 14 | 18 из 20 | 9 | 14 | 17 из 20 |
| navai-base | lit | 9 | 14 | 16 из 20 | 9 | 14 | 16 из 20 |
| navai-small | lit | 8 | 14 | 16 из 20 | 8 | 14 | 16 из 20 |
| vosk-uz | lit | 6 | 11 | 14 из 20 | 6 | 11 | 14 из 20 |
| xorazm-turbo | lit | 8 | 10 | 14 из 20 | 8 | 10 | 14 из 20 |
| zipformer-uz | lit | 8 | 13 | 14 из 20 | 8 | 13 | 14 из 20 |
| groq-large-hint | lit | 6 | 8 | 12 из 20 | 6 | 8 | 12 из 20 |
| groq-turbo-hint | lit | 3 | 6 | 11 из 20 | 3 | 6 | 11 из 20 |
| groq-turbo | lit | 2 | 2 | 7 из 20 | 2 | 2 | 7 из 20 |
| groq-large | lit | 3 | 4 | 6 из 20 | 3 | 4 | 5 из 20 |
| groq-large | ru | 5 | 5 | 5 из 5 | 5 | 5 | 5 из 5 |
| groq-turbo | ru | 5 | 5 | 5 из 5 | 5 | 5 | 5 из 5 |
| vosk-ru | ru | 5 | 5 | 5 из 5 | 5 | 5 | 5 из 5 |
| zipformer-ru | ru | 5 | 5 | 5 из 5 | 5 | 5 | 5 из 5 |
| эталон | ru | 5 | 5 | 5 из 5 | 5 | 5 | 5 из 5 |

Новая база стоит в приложении с 21.12 09:12. Прежняя взята из резервной копии switch.py.

## Каждая фраза

Число — доля ошибок в словах для этой фразы после нормализации.

### ваш голос, узбекский

**lit_01.** Эталон: Oylikni uch hafta kechiktirishdi. Buning uchun menga kompensatsiya toʻlanadimi?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-base | 11% | oylikni uch haftaga kechiktirishdi buning uchun menga kompensatsiya toʻlanadimi |
| navai-small | 11% | oylikni uch haftaga kechiktirishdi buning uchun menga kompensatsiya toʻlanadimi |
| vosk-uz | 33% | oyligini uch hafta kechiktirishni buning uchun menga kompensatsiya turadimi |
| zipformer-uz | 33% | oylikni uch harqaga kechik kirishdi buning uchun menga kompensatsiya to'lanadimi |
| xorazm-turbo | 67% | Oylikni 3 haftaya kechiktirishti, buning uchun minga kompensasiy toʻlanadi mi? |
| groq-large-hint | 89% | Oylikni uch qaftaya kechiktir ishti. Buni uchunmenge kampinsasiya tulayadi mi? |
| groq-large | 111% | Oylikni 3 haftaya keciktir isdi. Gunik 3-ün minge kampinsasiyat tulayadi mi? |
| groq-turbo | 111% | Oylikne 3 kaftaya keçiktirişti. Bu ne 3'ün menge kampinsas setulana deme? |
| groq-turbo-hint | 133% | Oylikne 3 haftaya keçiktir işte. Bu ne, üçün menge kampinsas setulana değil mi? |

**lit_02.** Эталон: Bir hafta oldin ishdan ketdim, hisob-kitob pulimni hali berishmadi. Qachon toʻlashlari kerak edi?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-base | 0% | bir hafta oldin ishdan ketdim hisob kitob pulimni hali berishmadi qachon toʻlashlari kerak edi |
| navai-small | 14% | bir hafta oldin ishdan ketdim hisob kitob qoʻlimni chala berishmadi qachon toʻlashlari kerak edi |
| vosk-uz | 14% | bir hafta oldin ishdan ketdim hisob kitob qo'limni fayli berishmadi qachon to'lashlari kerak edi |
| zipformer-uz | 29% | bir hafta oldin ishdan chetdim sop kitob qo'limni fali berishmadi qachon to'lashlari kerak edi |
| xorazm-turbo | 36% | Bir haftolding ishdan ketdim, soʻb kitob poʻlimni fali berishmadi, qachon toʻlashlari kerak edi, |
| groq-large | 86% | Bir xaftaldan ishtan kitdim. Sop kitab pulimna fali birishmadi. Kachon toleshlari kirak edi. |
| groq-large-hint | 86% | Bir xaftaldan ishtan kitdim. Sop kitab pulimna fali birishmadi. Kachon toleshilari kirak edi. |
| groq-turbo | 93% | 1 haftalda iştən keittim, sop kitap pulumda fəli birishmadi, qaçon tölashilari kirak idi? |
| groq-turbo-hint | 93% | Bir haftaludan iştən keittim, sop kitap pulumda fəli birishmadi, kaçon töləşiləri kirak idi? |

**lit_03.** Эталон: Ish beruvchi oylikni bir oyda necha marta berishi kerak?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-base | 11% | ish beruvchi oylikni har bir oyda necha marta berishi kerak |
| navai-small | 11% | ish beruvchi oylikni har bir oyda necha marta berishi kerak |
| vosk-uz | 22% | ish beruvchi oylik har bir oyda necha marta berishi kerak |
| zipformer-uz | 33% | ish beruvchi oylikni har bir oy da necha marta berishi kerak |
| xorazm-turbo | 56% | Ishberuvchi oylikni har bir oyda nicha marta berishi keraych. |
| groq-large-hint | 89% | Ishbir ucho oylikni har bir oydan nita merta birishi kiraj. |
| groq-turbo-hint | 89% | Kish bir uc oylikni hər bir oyda niča mertabirisi kirac. |
| groq-large | 100% | Kishbir ucho alikni her bir oyde nita merta birishi kiraj. |
| groq-turbo | 100% | Kish bir ucu olikni hər bir oyda niçam artabirisi kiraj. |

**lit_04.** Эталон: Kasalxonada yotganimda meni ishdan boʻshatishibdi. Shunday qilish mumkinmi?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| zipformer-uz | 12% | kasalxonada yotganimda meni ishdan bo'shatishdi shunday qilish mumkinmi |
| navai-small | 25% | kasalxonada yotganimda meni ishdan boʻshatishdi da shunday qilish mumkinmi |
| vosk-uz | 25% | kasalxonada yotganimizda meni ishdan bo'shatishda shunday qilish mumkinmi |
| navai-base | 38% | kasalxonada yotganimda meni ishdayam boʻshatishdi da shunday qilish mumkinmi |
| xorazm-turbo | 75% | Gazalxonada yotganimda meni ishtayim boʻshatishdi, Kana tushunday kilish mumkinmi. |
| groq-large-hint | 112% | Qesal xonade yot yanimda, meni ishtan bo'shatishdi. Qa shunday qilish, kimi mkimi? |
| groq-turbo | 112% | Quesalxonada yotgenimda meni ishtan boşa dişti. Qa shunday klish, ki mümkünmü? |
| groq-turbo-hint | 112% | Kesalxonada yotgenimda, meni ishtan boša ishdi, kaʻshinday kiliş, ki mümkünmü? |
| groq-large | 150% | Qesal xonade yot yanimda, mieni ishtayim boşa chisdi. Qa shunday kiliş, ki mümkünmi? |

**lit_05.** Эталон: Ishdan boʻshatilganim ustidan sudga qancha muddatda murojaat qilishim mumkin?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| vosk-uz | 11% | ishdan bo'shatilganini ustidan sudga qancha muddatda murojaat qilishim mumkin |
| navai-small | 22% | puchdan boʻshatilganim ustidan sidcha qancha muddatda murojaat qilishim mumkin |
| zipformer-uz | 22% | kuchdan bo'shatilganim ustidan sikka qancha muddatda murojaat qilishim mumkin |
| navai-base | 33% | rustam boʻshatilganim ustidan sizga qancha muddatda murojaat qilishi mumkin |
| xorazm-turbo | 44% | Kuchdan boʻshatilganim istudan sitka qancha muddatda murojaat kalishim mumkin. |
| groq-large-hint | 89% | ishdan bo'shatish. |
| groq-large | 100% | Qisdan boshat filganim istudansitka kancha muddatta muracat kalesha munkin. |
| groq-turbo | 111% | Füçten bošat filganem istudan sikka khanca muddette muraajat kalashem nümkün. |
| groq-turbo-hint | 111% | Kishtan bošhat filganem istudan, sikak hankha muddette muraġat kalashem nümkün. |

**lit_06.** Эталон: Shtat qisqarishi bilan ishdan ketyapman. Menga qancha ishdan boʻshatish nafaqasi beriladi?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-base | 0% | shtat qisqarishi bilan ishdan ketyapman menga qancha ishdan boʻshatish nafaqasi beriladi |
| navai-small | 0% | shtat qisqarishi bilan ishdan ketyapman menga qancha ishdan boʻshatish nafaqasi beriladi |
| zipformer-uz | 0% | shtat qisqarishi bilan ishdan ketyapman menga qancha ishdan bo'shatish nafaqasi beriladi |
| vosk-uz | 9% | shtat qisqarishi bilan ishdan ketyapman menga qancha a ishdan bo'shatish nafaqasi beriladi |
| xorazm-turbo | 18% | Shtat qisqarishi bilan ishdan ketyabman, menga qancha ishdan boʻshatish nafokasi beriladi, |
| groq-large-hint | 64% | Ishtat qiskarishi bilan ishtan kit yapman. Menga kancha ishtan bo'shatish nafaqasi beriladi. |
| groq-turbo-hint | 82% | Stats qisqarashi bilaan ishtan kitiapman, menga kancja ishtan bošatish nafaqasit beriladi. |
| groq-large | 91% | Qat qiskarishi bilan ishtan kit yapman, nengi kancha ishtan boshatish nafakasit beriladi. |
| groq-turbo | 91% | Stats qisqarashy bilaan ishtan kitiapman, menge kantsa ishtan bosatish nafakasit beriladi. |

**lit_07.** Эталон: Ikkita farzandimiz bor. FHDYO orqali ajrashsak boʻladimi yoki faqat sud orqalimi?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-small | 45% | ikki farzandim bor fygvay o orqali ajrashsak boʻlinadimi yoki faqat sud orqalimi |
| zipformer-uz | 45% | ikki farzandim bor fg orqali ajrashsak bo'linadimi yoki faqat sud orqali |
| navai-base | 55% | ikki farzandim bor fokusji uay oʻrqali ajrashsak boʻlinadimi yoki faqat sud orqalimi |
| groq-large | 82% | Iqtifar zandim bor, FIHDYO orqali ajashsak, bulinadi mi, yoki fakat sud orqali mi? |
| groq-large-hint | 91% | Iqtifar zandim bor. Fi ejdiyou orqali ajrashsak. Böly nadi mi, yoki fakat sud orqali mi? |
| xorazm-turbo | 91% | Ikki farzandim bor, F-A-J-Y-O orqali ajrashsak boʻlinadimi yoqki fakat sud orqalimi. |
| groq-turbo | 100% | Ikifarzandimbor, VH-D-Y-O orkali erzresak bulnadimi yoki fagatsut orkali. |
| groq-turbo-hint | 100% | Ikyfairzandimbor, VH-D-Y-O orkali, ajrashish, bulnadimi, yoki, fagatsut orkali, mehn. |
| vosk-uz | 100% | ikki farzandim bor fey yuvay o orqali aj ajrashish sak bo'linadi mi yoki faqat sud orqali |

**lit_08.** Эталон: Ajrashsak, oʻgʻlimiz kim bilan qoladi?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-small | 0% | ajrashsak oʻgʻlimiz kim bilan qoladi |
| zipformer-uz | 0% | ajrashsak o'g'limiz kim bilan qoladi |
| navai-base | 20% | ajirsak oʻgʻlimiz kim bilan qoladi |
| vosk-uz | 40% | aziz sak o'g'limiz kim bilan qoladi |
| xorazm-turbo | 40% | Ajritsak oʻlimiz kim bilan qoladi. |
| groq-large | 60% | Әcərsək, əqlamiz kim bilan qolari? |
| groq-large-hint | 60% | Ajrashshak oʻlamiz kim bilan qolari. |
| groq-turbo | 80% | Azrsek oğlamız kim blankoladır? |
| groq-turbo-hint | 80% | ajrashish, oğlamiz kim blanqoladi? |

**lit_09.** Эталон: Mashinani nikohda olganmiz, lekin erimning nomida. Ajrashganda yarmi menga tegadimi?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-base | 10% | mashinani nikohda olganmiz lekin erimning nomida ajrashganda yarim menga tegadimi |
| zipformer-uz | 10% | mashinani nikohda olganmiz lekin erimning nomida ajrashganda yarimay menga tegadimi |
| navai-small | 20% | mashinani nigohda olganmiz lekin erimning nomida ajrashganda yarimi menga tegadimi |
| vosk-uz | 50% | mashinani nigoh tolganmiz lekin erimning nomida ajrashishgandan yaramay menga tegadi |
| xorazm-turbo | 70% | Mashinani nigoxto olganmiz liki irimning nominda ajishganda igarimi mengga tegadimi. |
| groq-large | 100% | Maşinanen nigohtal gəmiz liki irimnin nolade acişgənde yarimi mingə tigədimi. |
| groq-large-hint | 100% | Mashinanan nigoxta oligamiz liki iriminin nolade ajrashiganda ijarami minget digadimi. |
| groq-turbo | 100% | Masinane niqohto oligamiz liki irimni nama da azishganda iqarimi mingga tegadimi? |
| groq-turbo-hint | 140% | Mašina nə qohto oligənmiz liki irimnin nama da, ajrashgendə ijara mi, mehnge tegədi mi? |

**lit_10.** Эталон: Uchta bolaga aliment uchun oylikning qancha qismi ushlab qolinadi?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-base | 11% | ikkita bolaga aliment uchun oylikning qancha qismi ushlab qolinadi |
| navai-small | 11% | kechda bolaga aliment uchun oylikning qancha qismi ushlab qolinadi |
| zipformer-uz | 11% | uchta bolaga element uchun oylikning qancha qismi ushlab qolinadi |
| xorazm-turbo | 44% | Uchlab olaga aliment uchun oilikning tancha qismi ushlab qolinadi. |
| vosk-uz | 56% | nechta bolaga ilmen uchun oylik ning kancha qismi ushlab qolinadi |
| groq-large-hint | 67% | ishda, bo'layi, aliment, uchun, oyliknin, kanchak kismi, ushlab, kolnadi. |
| groq-turbo-hint | 89% | Ustabola'yya alimiyyant üçün oylikinin tanca qismi ušlap kolunadir. |
| groq-large | 100% | Ixta balaya element üçün olidnin kancha kismi uxlab kolinadi. |
| groq-turbo | 100% | үшлаболага аліментизу үшін ойлигнің танча кысмі үшлаб колына ды. |

**lit_11.** Эталон: Sobiq erim yarim yildan beri aliment bermayapti. Unga qanday jazo bor?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-base | 0% | sobiq erim yarim yildan beri aliment bermayapti unga qanday jazo bor |
| navai-small | 0% | sobiq erim yarim yildan beri aliment bermayapti unga qanday jazo bor |
| zipformer-uz | 0% | sobiq erim yarim yildan beri aliment bermayapti unga qanday jazo bor |
| vosk-uz | 18% | sobiq erim yarim yildan beradi men bermayapti unga qanday jazo bor |
| xorazm-turbo | 45% | Sobiq erim yarim yildan beri aliment bermay atti, Oʻnga kanday jazo doʻr, |
| groq-large-hint | 55% | Sobok erim yarim ijdan beri aliment birmeyatdi. Unge kandayi jazo do'r. |
| groq-large | 73% | Sobok erim yarim yildan biri alimin bir mayaddi unge kandayi jazo dord. |
| groq-turbo | 82% | Sobuk yirmi-yirmi yıldan beri aliment bermaetdi, o'nge kandai jazoo dor. |
| groq-turbo-hint | 82% | sobuk yrim-yarim ildan beri aliment birmae attı, ongya kandai jazoo dor. |

**lit_12.** Эталон: Shartnoma bilan ijarada turaman. Uy egasi meni muddatidan oldin chiqarib yubora oladimi?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-base | 0% | shartnoma bilan ijarada turaman uy egasi meni muddatidan oldin chiqarib yubora oladimi |
| navai-small | 0% | shartnoma bilan ijarada turaman uy egasi meni muddatidan oldin chiqarib yubora oladimi |
| zipformer-uz | 0% | shartnoma bilan ijarada turaman uy egasi meni muddatidan oldin chiqarib yubora oladimi |
| vosk-uz | 8% | shartnoma bilan ijarada turaman uy egasi meni muddatidan oldin chiqarib yuborar oladimi |
| xorazm-turbo | 17% | Shartama bilan ijarada turaman, Büy egasi meni muddatidan oldin chiqarib yubora oladimi? |
| groq-large-hint | 58% | Shartnoma bilan icarada turaman, bugi igasi meni muddatda da oldan chikarib yubora oladimi? |
| groq-turbo-hint | 83% | shartnama bilan icaradad turamayan, büyük egési meni muddati'dan oldan çıxarıp yubara oladimu? |
| groq-turbo | 92% | шартнама білянгийцараді тұра маан бүйг егесі мені мүддәттіда олдын чықарып юбора олады мү? |
| groq-large | 108% | Şartlama bilen icerada tura men, Büyü egesim yeni muddatda da oldan çikarib yubara oladimi? |

**lit_13.** Эталон: Ijaradagi uyda quvur oqyapti. Taʼmirga kim toʻlaydi, menmi yoki uy egasimi?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-base | 27% | ijaradagi uy quvur oqyapti taʻmirga kim toʻlaydi meni yoki uy egasiman |
| navai-small | 36% | ijaradagi uy kvok oqayapti taʻmirga kim toʻlaydi meni yoki uy egasimi |
| zipformer-uz | 45% | ijaradagi uyqur voqeyapti istamirga kim to'laydi meni yoki uy egasimi |
| vosk-uz | 64% | ijaradagi uy g'ubor hokimiyati yanvar kim joylaydi miyani yoki uy egasi |
| xorazm-turbo | 64% | Ijradagi uy quvur okiyabdi, Damirga kim toʻlaydi, meni yo ke uy egasimi? |
| groq-large | 73% | Iceredagi uy kubur okiyabdi, tamirdge kim tolaydi, meni yoki uy egesimi. |
| groq-large-hint | 73% | Ijiradagi uy kubur okiyabdi. Tamirgi kim tolaydi? Meni yoki uy egesimi? |
| groq-turbo | 91% | Игирадаги үй кубур океяды дамирггэ ким төлэиды мені яки үй игасамі. |
| groq-turbo-hint | 100% | ijara dagi ui kubur oki adi damirge kim tölaydi meni yoki ui igesama? |

**lit_14.** Эталон: Uy egasi ijara shartnomasini yozma tuzishni istamayapti, ogʻzaki kelishaylik deyapti. Shunday boʻladimi?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-small | 8% | uy egasi ijara shartnomasini yozma tuzishni istamayapti ogʻzaki kelishaylik deyapti shunday boʻldimi |
| navai-base | 25% | uy egasi ijara shartnomasini yozma tuzishni istaymayapti ogʻzaki kelishsaylik deyapti shunday boʻldimi |
| zipformer-uz | 42% | eng egasi ijara shartnomasini yozma tuzishni istamayapti og'zaga kelish elishsaydi kelishaylik deyapti shunday bo'ldimi |
| xorazm-turbo | 58% | Oʻy egasi ijarash atnamasini yozma tuzishni istamayabdi, Oʻzaki kelishaylik deyabdi, shunday boʻldimi. |
| groq-large-hint | 75% | Uy ige si ijara shartnomasi, sanay yozma tuzishni iste'meyyabdi, oğzaki kilişeylik diyabdi, shunday buldumi? |
| vosk-uz | 75% | uy egasi ijara shartnomasi saman yozma suzishni istayman yapti og'zaki keres ilish sayin kelishaylik deyapti shunday bo'ldimi |
| groq-turbo | 108% | U iqesi icara shatnamas, sani yozma tüzüşini isteyemeyyabdi, ozaki kilishiylik diyabdi, shundey buldu mı? |
| groq-turbo-hint | 108% | Uy ijasi, ijara, shartnomasi, na, yozma, tüzüşni isteyemeyyabdi, ozaki kilish, ilishseylik, kilisheylik diyabdi, shundeyi buldu mə? |
| groq-large | 125% | U ygesi icera xatnamas, sanay yozma tüzishni istey mey yabdi, o zaki kilişeylik diyabdi, xunday buldumi? |

**lit_15.** Эталон: Kurtka oldim, uyda kiysam kichik ekan. Doʻkon uni almashtirib berishi shartmi?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-base | 18% | kurtga oldim uyda kiysam kichik ekan doʻkon uni almashtirib berishim shartmi |
| navai-small | 18% | furtga oldim uyda kiysam kichik ekan doʻkon uni almashtirib berishni shartmi |
| vosk-uz | 27% | qurtga oldim uyda kiysam kichik ekan degan uni almashtirib berishni shartmi |
| zipformer-uz | 27% | g'urcha oldim uyda kiysam kichik ekan do'kon o'n almashtirib berishni shartmi |
| xorazm-turbo | 64% | Qurtka oldim, oʻyda kiysam kichik egan, Dukon oʻni almashtirib berishni shartmin. |
| groq-large-hint | 91% | qurtka aldim, uyda qilsam kichikekand, dokan onu almestarib birishni shartmim? |
| groq-large | 100% | Kurt ka aldam, üyde kizam kicikeykan, dokan onu almestirib birishni shartmim? |
| groq-turbo-hint | 118% | Qurt ka oldum, uydə kiisəm kiçik ikən, dökən onu əlməstirib, biya yorishini şartmı? |
| groq-turbo | 155% | Qurt ka oldum, üyidə kiisəm kiçik ikən, dökən onu əlməstirib, bir əlməstirib, bir əlməstirib, bir əlməstirib şərtmim? |

**lit_16.** Эталон: Yangi telefonim ikki kunda buzilib qoldi. Pulimni qaytarib olsam boʻladimi?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-small | 0% | yangi telefonim ikki kunda buzilib qoldi pulimni qaytarib olsam boʻladimi |
| navai-base | 10% | yangi telefonim ikki kunbi buzilib qoldi pulimni qaytarib olsam boʻladimi |
| zipformer-uz | 30% | yangi telefonim ikki kun va buzilib qoldi pulimni qaytarib olsam bo'ladi |
| vosk-uz | 40% | yangi telefonim ikki kun va buzilib qoldi qo'limga qaytarib olsam bo'ladi |
| groq-large-hint | 50% | Yangi telefonum ik kunda buzolip qoldi, pulimda qaytarib olsam bolarim. |
| xorazm-turbo | 50% | Yangi telefonim ikki kunba buzilip qoldi, Pulumni qaytarab oʻlsam boʻladimi, |
| groq-large | 70% | Yangi telefonun ik kunda buzulip koldi pulimni kaytarip olsan boladini |
| groq-turbo-hint | 80% | Yenge telefonum iki kunda buzulup koldu, pulumda kaytarıp olsam buladın. |
| groq-turbo | 90% | Yenge telefonum 2 gün de buzulip koldu pulumda kaydarip olsam buladın. |

**lit_17.** Эталон: Men 59 yoshdagi erkakman. Pensiyaga qachon chiqaman?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-base | 12% | men ilk toʻqqiz yoshdagi erkakman pensiyaga qachon chiqaman |
| navai-small | 12% | men ilk toʻqqiz yoshdagi erkakman pensiyaga qachon chiqaman |
| vosk-uz | 25% | men elektr toki yoshdagi erkakman pensiyaga qachon chiqaman |
| zipformer-uz | 25% | men elektr yoshdagi erkakman pensiyaga qachon chiqaman |
| xorazm-turbo | 50% | Men elik doqqiz yoshta gergakman, Pensiyaga qachon chiqaman. |
| groq-large | 88% | Men ilik dokiz yosdak yerkekmen pensiyaya kachon chikaman. |
| groq-large-hint | 88% | Men ilik dokiz joxtagi erkekmen pensiyaya qaçon chikaman. |
| groq-turbo | 88% | мен илитокки зауштаги еркекмен пенсияге качон шыгаман. |
| groq-turbo-hint | 100% | mehn ilik tokký zyarsta yerkekmen pensiyaghe kachon chikaman. |

**lit_18.** Эталон: Atigi 10 yil ishlaganman. Menga pensiya berishadimi?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-small | 14% | atigi oʻn yil ishlaganman menga pensiya beriladimi |
| zipformer-uz | 29% | itiga o'n yil ishlaganman menga pensiya beriladimi |
| navai-base | 43% | ertaga oʻn yil ishlaganman yanga pensiya beriladimi |
| xorazm-turbo | 57% | Atiga oʻn yil ishla gamma, menga pensiya beriladim. |
| groq-turbo | 71% | Әтіген 10 yыл işлайген мәлмейнге пенсия берледі мәлмейнге? |
| vosk-uz | 71% | etiga o'n yil ishlagan va miyangga pensiya beriladimi |
| groq-large | 100% | Әtiga oyl ishle gyanma mienge pensiya berladi mi? |
| groq-large-hint | 100% | Atyga oyl ishla jamma, menge pensiya beriladi mi? |
| groq-turbo-hint | 100% | Ətiga on yil ishile gammē, mehnge pensiya berladi mə? |

**lit_19.** Эталон: Kamera tezlikni 30 kilometrga oshirganimni olibdi. Qancha jarima toʻlayman?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-small | 22% | kamera tezlikni oʻttiz kilometrga oshirganmi olibdi qancha jarima toʻlagan |
| navai-base | 44% | kamerotestlikni oʻttiz kilometrga oshirgani olibdi qancha jarima toʻlayapti |
| vosk-uz | 44% | romero tezlikni o'ttiz kilometrga oshirganini oshirilganmi olibdi qancha jarima |
| zipformer-uz | 44% | ramera tezlikni o'ttiz kilometrga oshirganini oshirganmi olibdi qancha jarima to'la |
| xorazm-turbo | 56% | Kamera tezlikni 30 km gòshirgammi olibdi. |
| groq-turbo-hint | 67% | kamera tezlikni 30 km oshirgenmi olybdi, kanchi jari matolek? |
| groq-large | 89% | Қамера тезликні 30 километрге ошырген ми? Қанчи джерима төлі? |
| groq-large-hint | 89% | qamera tezlikni otts kilometrgi oshirgenmi, olybdi, kanchi jarimat olegi? |
| groq-turbo | 89% | қамера тезликні 30 км ошыргені олыпды. |

**lit_20.** Эталон: YHXB jarimasini darrov toʻlasam, chegirma boʻladimi?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-small | 33% | yuayg xp jarimasini darrov toʻlasam chegirma boʻladimi |
| xorazm-turbo | 33% | YAXP jarimasini barrov toʻlasam chegirma boʻladimi. |
| zipformer-uz | 33% | voy-ex jarimasini darrov to'lasam chegirma bo'ladimi |
| navai-base | 50% | whaqiqiy jazirama sanat darrov toʻlasam chegirma boʻladimi |
| vosk-uz | 50% | voy ey ekspert jarimasini darrov to'lasam chegirma bo'ladimi |
| groq-large | 100% | YAGXP jari masanin dar rotolesan chegirma boladimi. |
| groq-turbo-hint | 117% | yajxp jari masani da rautolasam, cheqirma boladimi? |
| groq-large-hint | 167% | Y-A-G-X-P, jarimasanin, darro tolasan, chigirma boladimi. |
| groq-turbo | 217% | Y, A, G, X, B, jari masani da raw tolasan chegirima boladi mi? |

### ваш голос, русский

**ru_01.** Эталон: Зарплату задержали на три недели. Положена ли мне за это компенсация?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| groq-large | 18% | Зарплату задержали на три недели. Положена ли мне какая-то компенсация? |
| groq-turbo | 18% | Зарплату задержали на 3 недели. Положена ли мне какая-то компенсация? |
| zipformer-ru | 18% | зарплату задержали на три недели положена ли мне какая-то компенсация |
| vosk-ru | 45% | зарплату задержания три недели положено ли мне какая-то компенсация |

**ru_02.** Эталон: С кем останется сын, если мы разведёмся?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| groq-large | 0% | С кем останется сын, если мы разведемся? |
| groq-turbo | 0% | С кем останется сын, если мы разведемся? |
| zipformer-ru | 0% | с кем останется сын если мы разведёмся |
| vosk-ru | 57% | с кем останется цен если мы раз ведём себя |

**ru_03.** Эталон: Снимаю квартиру по договору. Может ли хозяин выгнать меня раньше срока?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| groq-large | 0% | Снимаю квартиру по договору. Может ли хозяин выгнать меня раньше срока? |
| groq-turbo | 0% | Снимаю квартиру по договору. Может ли хозяин выгнать меня раньше срока? |
| zipformer-ru | 0% | снимаю квартиру по договору может ли хозяин выгнать меня раньше срока |
| vosk-ru | 18% | снимая квартиру по договору может для хозяин выгнать меня раньше срока |

**ru_04.** Эталон: В съёмной квартире потекли трубы. Кто должен платить за ремонт, я или хозяин?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| groq-large | 0% | В съемной квартире потекли трубы. Кто должен платить за ремонт? Я или хозяин? |
| zipformer-ru | 0% | в съёмной квартире потекли трубы кто должен платить за ремонт я или хозяин |
| groq-turbo | 8% | В съемной квартире подтекли трубы. Кто должен платить за ремонт, я или хозяин? |
| vosk-ru | 31% | съёмной квартире по текли трубы кто должен платить со ремонт я или хозяин |

**ru_05.** Эталон: Новый телефон сломался через два дня. Могу я вернуть деньги?

| Вариант | Ошибки | Распознано |
|---|---:|---|
| groq-large | 20% | Новый телефон сломался через два дня. Могу ли я вернуть свои деньги? |
| groq-turbo | 20% | Новый телефон сломался через два дня. Могу ли я вернуть свои деньги? |
| zipformer-ru | 20% | новый телефон сломался через два дня могу ли я вернуть свои деньги |
| vosk-ru | 40% | новый телефон сломал за через два дня могу ли я вернуть свои деньги |

### Sofi-UZ, 11 записей

**fb957f40.** Эталон: Menga yangi daftar ochib, sarlavha yozing.

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-base | 0% | menga yangi daftar ochib sarlavha yozing |
| navai-small | 0% | menga yangi daftar ochib sarlavha yozing |
| vosk-uz | 0% | menga yangi daftar ochib sarlavha yozing |
| zipformer-uz | 33% | menga yangi daflar ochib salavha yozing |
| groq-large-hint | 67% | Mengi yangi daftar očib sarlauga jozin. |
| xorazm-turbo | 67% | Mingi yangi daftar oʻchib, sirlavgʻa yoʻzing. |
| groq-turbo-hint | 83% | Menga yengi dæftar, očib sarlaluga yózim. |
| groq-large | 100% | Mengi yengi daftar o chib sarlauga yozin. |
| groq-turbo | 100% | Mingi yangi daftar o cib sarlau ga yozin. |

**3abc1536.** Эталон: Manga Xivaga boradigan avtobusni topgin.

| Вариант | Ошибки | Распознано |
|---|---:|---|
| groq-large-hint | 100% | Maa xiva wara ta'afto usotapan. |
| groq-turbo | 100% | Maa hiwa waradahfto usadahpun. |
| navai-base | 100% | mohi vohidov avtobus topin |
| navai-small | 100% | mohiy va oboradan oftoblsa topin |
| vosk-uz | 100% | ammo xiva borada avtobus topadi |
| xorazm-turbo | 100% | Moh, yivo, borodon avtobusi, toping. |
| zipformer-uz | 100% | mohivo borada avtobusi toping |
| groq-large | 120% | Maa xiva wara do afto usotapon. |
| groq-turbo-hint | 120% | mahi wa barata, afto, ushda, bo'n. |

**a81896dd.** Эталон: Shu kontaktga yangi номер yozib qo‘y.

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-small | 0% | shu kontaktga yangi nomer yozib qoʻy |
| navai-base | 33% | shu kontaktga yangin umr yozib qoʻy |
| xorazm-turbo | 33% | Shu kontaktka yangi numer yozib qoʻy. |
| zipformer-uz | 33% | shokka kontaktga yangi nomer yozib qo'ydi |
| vosk-uz | 50% | shu kontaktda yangi nomlari yozib qo'ying |
| groq-large | 83% | Shukkan takke yangi nomeryaz koy. |
| groq-large-hint | 100% | Shukkantaqte yangin umiryazukoy. |
| groq-turbo | 100% | Shukkan takke yangin umirya uskoy. |
| groq-turbo-hint | 100% | šub kontaqke, yangin umirioz koi. |

**b830ec94.** Эталон: Sofi, настройкиni ochib ber.

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-base | 50% | sofinal chiroyiga ochib ber |
| navai-small | 50% | sofina siroiga ochib ber |
| vosk-uz | 75% | so'fiy och ber |
| xorazm-turbo | 75% | Sofina sroki oʻchib ber. |
| groq-large | 100% | Sofyanat sroyhiyo cheper. |
| groq-large-hint | 100% | Sofina tsroikio, chepir. |
| groq-turbo | 100% | Sofina, сройки отча, пир. |
| groq-turbo-hint | 100% | Sofina sroiki, očip, pierd. |
| zipformer-uz | 100% | shofinas roygoj be |

**f39fa391.** Эталон: Bugungi ob-havo ma’lumotini ayting.

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-base | 20% | bugungi ob havo maʻlumotlarini ayting |
| navai-small | 20% | bugungi ob havo maʻlumotlarini ayting |
| zipformer-uz | 20% | bugungi ob-havo ma'lumotlarini ayting |
| vosk-uz | 40% | bugungi ob havo ma'lumotlarini aytmang |
| xorazm-turbo | 40% | Bugungi obi-havo malumotlarni ayting. |
| groq-large-hint | 80% | Bugungi obohawa malamatar naitim. |
| groq-large | 100% | Biyinjih obo xawo malamatar naiting. |
| groq-turbo | 100% | Bugüngif obohawa malumatdar nai din. |
| groq-turbo-hint | 120% | Büyüngi obo hawa malumatdar nai diyim. |

**d7e72fc8.** Эталон: Menga yangi daftar ochib, sarlavha yozing.

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-base | 50% | menga yangida qaroitishib sarlavha yozing |
| navai-small | 50% | menga yangida qaro tushib sarlavha yozing |
| vosk-uz | 50% | menga yangidan karochi sarlavha yozing |
| zipformer-uz | 50% | menga yangida qarovchi sarlavha yozing |
| groq-large | 83% | Mingi yangi daftara uchib, salawkayozing. |
| groq-large-hint | 83% | Mengi yengi daftara uchib, salawqa yozing. |
| groq-turbo | 100% | Mengi yengi dəftar alçıb, salam xayozin. |
| xorazm-turbo | 100% | Mengi yangidaq, taro uchib, sarlovxay ozing. |
| groq-turbo-hint | 117% | Mengi yengi dəftar alçıb, sallahu qayyo zinq. |

**c4298b8a.** Эталон: Manga Xivaga boradigan avtobusni topgin.

| Вариант | Ошибки | Распознано |
|---|---:|---|
| groq-large | 100% | So, vara danftogus, tapan. |
| groq-large-hint | 100% | So, wara dāntō gus' tōpan. |
| navai-base | 100% | javoburadan toʻgʻrisi topam |
| navai-small | 100% | soʻl oborador toʻgʻrisida topaman |
| vosk-uz | 100% | bu borada avtobus |
| xorazm-turbo | 100% | Zoʻo borodon of toʻgʻisi topolim. |
| zipformer-uz | 100% | farg'onadan avtobusi topa |
| groq-turbo-hint | 120% | so, abara da nöf tolgusu tapın. |
| groq-turbo | 140% | So, abara don't talk to stop on. |

**27381645.** Эталон: Ertalab meni vaqtli uyg‘otgin.

| Вариант | Ошибки | Распознано |
|---|---:|---|
| groq-turbo | 75% | ertalab menevahatla uyugatan |
| navai-small | 75% | artalabman vaqtli uygʻotin |
| vosk-uz | 75% | ertalab malovo |
| groq-large | 100% | Әртәләп мән вахтлы ұйғатан. |
| groq-turbo-hint | 100% | ʻertalep menevahatla uygatan. |
| navai-base | 100% | artalabman vaqtida uygʻotin |
| zipformer-uz | 100% | ertalabman vaqtda uyg'ota |
| xorazm-turbo | 125% | Mar talab mani vohotli uygʻotan. |
| groq-large-hint | 150% | ʻAʻr talab man waʻtla ʻuwa tan. |

**e8a5f346.** Эталон: Shu oynani yopib, daftarimni ochgin.

| Вариант | Ошибки | Распознано |
|---|---:|---|
| zipformer-uz | 60% | oynani yopib dabcharamni ochin |
| navai-base | 80% | oynani yopib deb karimni oching |
| navai-small | 80% | oynani yopib deb karimni ochib |
| groq-large | 100% | Aynani yapup defterimna achin. |
| groq-large-hint | 100% | Aynani yapub deftaramna ajan. |
| groq-turbo | 100% | Aynanı yapıp defterimle açın. |
| groq-turbo-hint | 100% | aynanı yapıp defterimle açın. |
| vosk-uz | 100% | yo karimni shirin |
| xorazm-turbo | 100% | Oynoni yokib dab tarimlochon. |

**113dc450.** Эталон: Uchrashuv boshlanishidan avval xabar bering.

| Вариант | Ошибки | Распознано |
|---|---:|---|
| navai-base | 0% | uchrashuv boshlanishidan avval xabar bering |
| navai-small | 0% | uchrashuv boshlanishidan avval xabar bering |
| vosk-uz | 0% | uchrashuv boshlanishidan avval xabar bering |
| zipformer-uz | 0% | uchrashuv boshlanishidan avval xabar bering |
| groq-turbo | 80% | Kirašo başlančidan avvel xabar berin. |
| xorazm-turbo | 80% | Uchra shoʻ boʻshlanichdan avval xobar bering. |
| groq-turbo-hint | 100% | ujira, so, boʻshništa əvvəl xabər bering. |
| groq-large | 120% | yu churashu boshran shida abal xabar birin. |
| groq-large-hint | 120% | Uyda, ishda, boʻladi? Uyda, ishda, boʻladi? |

**19c95fb5.** Эталон: Bugun havo namligi nechaga tengligini ayting.

| Вариант | Ошибки | Распознано |
|---|---:|---|
| vosk-uz | 50% | bugun ob havo namligi nechaga teng lekin ayting |
| navai-base | 67% | menga ob havo namlagan nechchaga tengligini ayting |
| zipformer-uz | 67% | bunga ob-havo namlagan yetishaga tengligini ayting |
| navai-small | 83% | bizga ob havo namlagan yetishar dengligini ayting |
| xorazm-turbo | 100% | Buga obi xova namlagi yetishaga teyingligina ayting. |
| groq-large | 133% | Riga abo xova namlegin yi chege ting-ting. |
| groq-turbo-hint | 133% | Buga abu hawa namlegi nii çeqet diinlegini aytin. |
| groq-large-hint | 150% | Uyga, abo xova namregin yi cheget eyn legana aytin. |
| groq-turbo | 150% | Bülge abu hava namlegi nii çeget diin legin haidin. |

## Как повторить

```powershell
Set-Location -LiteralPath 'E:\Ai Projects\LexSim'
$py = '.\tools\asr\.venv\Scripts\python.exe'
& $py -B -X utf8 .\tools\asr\run.py zipformer-uz
& $py -B -X utf8 .\tools\asr\search.py <пустая папка для копии проекта>
& $py -B -X utf8 .\tools\asr\score.py
```

Ответы моделей лежат в `data/asr_test/results/*.jsonl`, сводка в `summary.md`. Всё это закрыто в `.gitignore`.
