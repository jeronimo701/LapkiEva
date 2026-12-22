# Встроенная S2 в Лапках Евы 1.1.15

Интеграция добавлена в личной версии 1.1.13 (package ru.nanospora.fairykeyboard, base v1.1.12 67a1034; code 30 → 31), затем сохранена в 1.1.14 и 1.1.15 (code 33). Интерфейс, Fairy, диктовка и перефразирование Qwen сохранены. S2 выполняется отдельно в закрытом процессе :lapki_nextword, через same-UID Messenger; передаются только ограниченные последние три слова. Это необязательное дополнение строки подсказок после завершённого русского слова, не автозамена и не отправка текста. Qwen не заменяет.

## Происхождение

Источник — официальный Govorun v2.2.112, commit b95296c4b1b8337c130491d9745fe4134fed86d6:
https://github.com/amidexe/govorun-lite/releases/tag/v2.2.112
SHA-256 исходного APK: 9926b4d32dabc5a2019b1c56de2fe8ffeb26f7c5437bc18e85b6a28f7ce980a4.
Официальный рецепт восстановления ресурсов:
https://github.com/amidexe/govorun-lite/blob/v2.2.112/android/scripts/download-runtime-assets.sh

Встроенные ресурсы проверены и не модифицированы:

| Файл | SHA-256 |
|---|---|
| model.gguf | 854b1c41252e898b49d622b6a50d608d8d0c42841ffea99886df186d0a93b590 |
| tokenizer.model | 375e171c945dc3d6f3734a7c3d905b5280e47c4762852dd9e21be0f6c0cce29f |
| catalogue-v2.bin | a21a0bb28444c6cc3dd899346f4658b2b81b61fcb81ab64408aef5c135dc5bab |

Путь ресурсов: embedded-keyboard/src/main/assets/prefix-ranker/govorun-ru-s2-q8. Предсобранный нативный рантайм и C++-мост сохранены, см. embedded-keyboard/prefix-native, embedded-keyboard/src/main/jniLibs/arm64-v8a. S2 (llama.cpp/ggml b13097 MIT и SentencePiece 0.2.1 Apache 2.0) остаётся в отдельном процессе от Qwen (llama.cpp b13032). Встроенный Qwen-рантайм сохраняет свою лицензию; опционально его можно пересобрать используя -PlapkiLlamaSrc с проверенным исходником b13032, commit 845648f8a0a74c018feeb2209df046b16cb7522a.

## Лицензии

Владелец выпуска подтвердил получение разрешения автора на распространение S2 в составе этого релиза. Это не объявление новой публичной лицензии на веса/токенизатор и не разрешение отдельно переиздавать или сублицензировать их. Сохранены оригинальные уведомления embedded-keyboard/src/main/assets/licenses/prefix-ranker: FineWeb2 ODC-By 1.0, Tatoeba CC BY 2.0 France и список авторов, источники каталога и лицензии нативных рантаймов. Не заменять эти уведомления общей кодовой лицензией.

В 1.1.15 добавлены точные таблицы RSU1 (Tatoeba CC BY 2.0 France) и RYO1 (OpenCorpora CC BY-SA 4.0), с исходными атрибуциями в licenses/russian-suggestions. SHA-256 russian-short-usage.bin: 380aad69f43db2d026d9304a750212e01dd6f3795b405a2e658b2700a2d7f57a; russian-yo-spellings.bin: 8e7e0dd3dae98ed59044f178a946519ae8040bade8fa799d5ef57d381e93f3e3. Уведомления GPL/MIT и других компонентов сохранены.

## Сборка

См. BUILDING.md. В проверочной облачной сборке неизменённый Rust swipe decoder 1.1.12 (SHA-256 06f630eb8058f68568e33a79b06062b337805d045d71bb8304aef13faad84cd1) был размещён в build/embedded-swipe-core/generated/swipe/jniLibs/arm64-v8a/libgovorunbeam.so; Gradle init script выставил только этому :swipe-core-android:buildSwipeDecoder задаче onlyIf { false }, остальные задачи выполнены. Обычная сборка этого исходного дерева выполняет decoder из исходников. Архив не включает инструментарий и закрытые ключи; внешние зависимости нужны для собственной сборки.
