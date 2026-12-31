# Сборка 1.1.23

Собирается из полного исходного архива с теми же Java/Gradle/SDK/NDK/Rust и зависимостями ниже. Google ML Kit SDK отсутствует в Лапках; самостоятельные компоненты устанавливаются отдельно. Подпись выполняется владельцем вне исходного архива; закрытых ключей нет. Проверки: tests/bridge/verify-production.py, tests/host/run-1.1.22.ps1 и актуальные Java policy tests. Исторические данные ниже относятся к прежним версиям.

# Сборка LapkiEva 1.1.19

Java 17, Gradle Wrapper 9.6.0, Android SDK 37.1, NDK 28.2.13676358, AGP 9.3.1, Kotlin 2.4.21, Rust target aarch64-linux-android и Python 3. Установите SDK/NDK и Rust отдельно, локальный `local.properties` не входит в архив. Первая сборка получает зависимости из Google Maven, Maven Central и Gradle Plugin Portal.

Обычная сборка ARM64:

```sh
bash gradlew :fairy:assembleRelease :fairy:verifyKeyboardRelease -PlapkiArm64=true
```

R8 в обычном release buildType включён; обфускация и shrinkResources выключены. Консервативные правила находятся в `fairy/proguard-release.pro`; весь собственный код/JNI и отражение сохранены, неиспользуемый код зависимостей оптимизируется. JSR305 подключён как compileOnly из Maven Central: `com.google.code.findbugs:jsr305:3.0.2` (Apache-2.0 по POM; JAR SHA-256 `766ad2a0783f2687962c8ad74ceecc38a28b9f72a2d085ee438b7813e928d0c7`), необходим только для метаданных аннотаций FBJNI, не включается как отдельный runtime dependency.

При сборке данного релиза использованы ранее проверенные неизменные ARM64 выходы native-компонентов: существующая генерация Rust swipe (локальный native-only hook), ранее обработанные NDK native outputs (stripReleaseDebugSymbols не повторялся). Обычный release DSL, R8 и compileOnly Maven-зависимость применены без R8 init-скрипта. Стандартная чистая сборка требует указанного NDK и Rust. Изменений в исходниках свайпа/S2/LLM/native нет. Полное сравнение всех ZIP-записей с проверенной Models-v2 R8 TEST: отличается только AndroidManifest.xml (версия), DEX/нативные библиотеки/модели/ресурсы побитово совпадают. Не заявляется побитовая воспроизводимость подписанного APK или чистой native-сборки на другом компьютере. Подпись выполняется владельцем релиза вне исходного архива.

Исходные RUP-словари остаются несжатыми, проверяет `:fairy:verifyKeyboardRelease`. Сборка моделей и лицензии: BUILDING-S2.md, BUILDING-RNNT.md, PROJECT-ORIGIN.md. Внешние голосовые модели GigaAM/Whisper скачиваются из закреплённых источников или предоставляются Мешочком.

Host-проверка политики выбора:

```sh
javac -d /tmp/lapki-policy fairy/src/main/java/ru/nanospora/fairykeyboard/SpeechModelsPolicy.java tests/host/SpeechModelsPolicyTest.java
java -cp /tmp/lapki-policy ru.nanospora.fairykeyboard.SpeechModelsPolicyTest
```


Подписанный APK: 93 716 425 байт (89,37 МиБ), SHA-256 `d2347631bb1cbc64e462c0a0e1995f7bab66eaa4ea5fdb6ac8aafe4623b11514`. Сертификат прежний: `3a37ea3125032361ce32634241611cc217f7b167369487be575abf166db62d24`; подпись APK v3 и zipalign проверены.


## 1.1.19
Same release build, native cache verified by SHA-256. AndroidManifest.xml is the only ZIP member changed between the tested test6 and 1.1.19 unsigned APK. For exact build verification use :fairy:verifyKeyboardRelease and SHA256SUMS.txt. See QA-LapkiEva-1.1.19.md.


## Candidate 1.1.20
Same pinned toolchain as 1.1.19. Run tests/host/run-1.1.20.ps1 for host tests. Host and Android release build passed; current candidate signed by original certificate. Previous hashes above describe older releases only. Use original production certificate and :fairy:verifyKeyboardRelease.


## Candidate 1.1.21
Same pinned build toolchain and verified native cache from 1.1.19 (unchanged through 1.1.20). Run tests/host/run-1.1.21.ps1. Original certificate, offline R8/lint and verifyKeyboardRelease passed. Embedded Markdown must remain byte-identical to root DEFAULT-RULES-1.1.21.md.


## Candidate 1.1.22
Same pinned build toolchain and verified native cache from 1.1.19 (unchanged through 1.1.21). Run tests/host/run-1.1.22.ps1. Original certificate, offline R8/lint and verifyKeyboardRelease passed. Embedded Markdown must remain byte-identical to root DEFAULT-RULES-1.1.22.md.
