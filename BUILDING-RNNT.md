# LapkiEva Android 1.1.16: RNNT и IT, тестовая сборка

Надстройка над проверенным v1.1.15 (b074dbc0045bb5896b6b0dd378ee75f133bb1c96). Обычная CTC сохраняется по умолчанию; RNNT и IT только по явному выбору. Не публиковать как стабильную версию без проверки Android.

## Runtime и веса
- ORT Android AAR из https://github.com/csukuangfj/onnxruntime-libs/releases/download/v1.28.2/onnxruntime-android-1.28.2.zip (AAR архив), SHA-256 01518867f78241138b6aa25925802e843a4fa9085af8d303d49e35bbb52aff4d. Проверяется конфигурацией Gradle. Лицензии Microsoft, Govorun и GigaAM в assets/licenses/gigaam-dev-it.
- Общая RNNT модель и IT-патч скачиваются отдельно, проверяются по частям. Источник базы — официальный APK Govorun v2.2.112, SHA-256 9926b4d32dabc5a2019b1c56de2fe8ffeb26f7c5437bc18e85b6a28f7ce980a4, размер 381050543. Используются только точные диапазоны ZIP, без установки APK или загрузки остальных байтов. См. LapkiRnntStore.java.
- ID Мешочка: gigaam-v4-rnnt и gigaam-dev-it-decoder. v2 provider: имя, размер и SHA проверяются до передачи ORT. Не объявлять их legacy CTC-моделями.
- Декодер IT: экспериментальный PR 45 Govorun, immutably pinned commit 169064c82fdb296b634eeef78913e2e2145711a5 и SHA-256 646c3bc98d319e1b3df7d04aefe29441c6c108d1b5aa9a5eeeb06a583335a29c.
- В APK не включаются новые ASR-веса. Исходники, runtime и лицензии включаются.

## Сборка
Использовать требования BUILDING.md, Gradle 9.6.0 / AGP 9.3.1 / Android SDK 37.1 / NDK 28.2.13676358 либо документированную сборку с неизменённым native swipe из проверенной версии.
```sh
bash gradlew :fairy:assembleRelease :fairy:verifyKeyboardRelease -PlapkiArm64=true
```
В локальном тестовом окружении без NDK использованы неизменённые native-библиотеки из подписанного оригинального v1.1.15 (SHA APK 74e4f593613394ac91a57541c0577cf25183658b7d1a655ab096150c60751c64):
- libgovorunbeam.so SHA-256 06f630eb8058f68568e33a79b06062b337805d045d71bb8304aef13faad84cd1, по BUILDING-S2.md.
- liblapki_llm.so: все 25 загружаемых ELF SHF_ALLOC секций побайтно идентичны исходному неочищенному бинарнику SHA de25daaf7b4aac3c37fca0719935960bb9ae8cbbe08bde81fdd43017e9dd7729; stripped SHA b74540f7c6a222343233a070c8d96d6213fabccb79988d0e2e2f17856876a8e6. Только для упаковки заменён выход stripReleaseDebugSymbols точным прежним бинарником, исходный файл не изменён. При обычной сборке NDK выполнит штатный strip.

Перед обновлением проверить сертификат прежней версии, пакет ru.nanospora.fairykeyboard, code 34, ARM64, Android 12+, CRC, отсутствие новых ASR-весов, лицензии и проверки :fairy:verifyKeyboardRelease. Не использовать новый ключ.
