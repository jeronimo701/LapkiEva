from pathlib import Path
p=Path(__file__).resolve().parents[2]
f=p/'fairy/src/main/java/ru/nanospora/fairykeyboard'
t=(f/'LapkiTranslation.kt').read_text(encoding='utf8'); s=(f/'LapkiTranslationSettings.kt').read_text(encoding='utf8'); b=(f/'MlKitBenchmarkSettings.kt').read_text(encoding='utf8')
assert 'splitOverride ?: splitLongText(context)' in t
assert 'getBoolean(SPLIT, true)' in t
assert 'MlKitTranslationPlan.plan(text, split)' in t
assert 'client.downloadModelIfNeeded(conditions.build())' in t
assert 'downloadModelIfNeeded' not in t[t.index('fun translate('):]
assert 'task.exception' in t and 'it.errorCode' in t and 'sdkError' in t and '[URL]' in t
assert 'Копировать ошибку загрузки' in s
assert 'MlKitBenchmarkSettings(context, status.ready && !status.busy)' in s
assert 'splitOverride = sample.split' in b
assert b.count('MlKitBenchCase(')==6 and 'withTimeoutOrNull' in b
assert 'SystemClock.elapsedRealtime()' in b and 'continuation.invokeOnCancellation' in b
assert 'MlKitBenchmarkSamples.SHORT' in b and 'MlKitBenchmarkSamples.LONG' in b
assert 'currentInputConnection' not in b and 'LapkiTranslation.select(' not in b and 'LapkiTranslation.download(' not in b
assert 'Копировать отчёт' in b and 'google_translate_attribution' in b
print('14 TEST6 download/benchmark/whole-mode source gates PASS')