# Происхождение и лицензии

Лапки Евы — независимая адаптация клавиатуры [Говорун](https://github.com/amidexe/govorun-lite) Дмитрия Киселёва (amidexe), исходная ревизия `f4c789672bc659eb02a9612c8e721d5b7d2360c6` (2.2.57). Это не официальный выпуск upstream.

Выпуск основан на проверенном снимке alpha.15. Для 0.1.0 изменены versionName/versionCode; исключён отдельный, не используемый клавиатурой модуль Мешочка. Полный код клавиатуры, нативного свайпа, данные, инструкции и уведомления компонентов включены.

Распространяемая клавиатура содержит GPL-3.0-only компоненты: см. LICENSE, embedded-keyboard/LICENSE и embedded-keyboard/swipe/native/LICENSE. Исходные MIT-компоненты сохраняют свою лицензию (UPSTREAM-MIT-LICENSE.txt). Остальные библиотеки, шрифты, встроенные словари и ресурсы сохраняют собственные лицензии и уведомления рядом с файлами. Powered by FUTO Swipe technology; см. уведомления в embedded-keyboard/swipe.

Внешние речевые и чат-модели не входят в комплект. Встроенные ресурсы ввода из официального исходного снимка сохранены для работоспособности и воспроизводимости клавиатуры.

1.1.15: точечная адаптация русской автокоррекции из Govorun v2.2.112 (b95296c4b1b8337c130491d9745fe4134fed86d6), без замены общего интерфейса. RSU1 Tatoeba CC BY 2.0 France и RYO1 OpenCorpora CC BY-SA 4.0; уведомления в assets/licenses/russian-suggestions. Полный APK SHA256 — 9926b4d32dabc5a2019b1c56de2fe8ffeb26f7c5437bc18e85b6a28f7ce980a4; оба индекса и исходный набор слов подтверждены.

В 1.1.13–1.1.15 дополнительно интегрирован S2 из Govorun v2.2.112, с неизменёнными файлами модели, токенизатора и каталога. Владелец выпуска подтвердил получение разрешения автора на распространение S2 в составе 1.1.15. Кодовая GPL/MIT-лицензия не является общей лицензией на веса. См. BUILDING-S2.md, исходный NOTICE.txt, Tatoeba-authors.txt и прочие уведомления в licenses/prefix-ranker.

Локальные предсобранные зависимости: sherpa-onnx (Apache 2.0, [upstream](https://github.com/k2-fsa/sherpa-onnx)), ONNX Runtime ([MIT](https://github.com/microsoft/onnxruntime)), ExecuTorch v1.6.0 (см. embedded-keyboard/swipe/EXECUTORCH-LICENSE и runtime/runtime-provenance.json), llama.cpp b13032 (см. fairy/src/main/assets/licences/llama.cpp-b13032.txt), b13097 + SentencePiece (см. licenses/prefix-ranker), Apache Commons Compress 1.27.1 ([Apache 2.0](https://commons.apache.org/proper/commons-compress/)). Уведомления исходного снимка сохранены без изменений. Точные SHA-256 локальных артефактов указаны в SOURCE-MANIFEST.json. Powered by FUTO Swipe technology — атрибуция видна также в настройках приложения.

28 декабря 2026 владелец подтвердил, что разрешение автора распространяется также на обновления Android Лапок Евы, включая 1.1.22. Три ресурса S2 побайтно совпадают с 1.1.15; отдельная публичная лицензия на веса не заявлена.
