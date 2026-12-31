from pathlib import Path
import hashlib, json, zipfile, struct
p=Path(__file__).resolve().parents[2]
root=p
f=p/'fairy/src/main/java/ru/nanospora/fairykeyboard'
a=(f/'FairyApp.kt').read_text(encoding='utf8')
v=(f/'FairyVoice.kt').read_text(encoding='utf8')
t=(f/'LapkiTranslation.kt').read_text(encoding='utf8')
s=(f/'LapkiTranslationSettings.kt').read_text(encoding='utf8')
m=(p/'fairy/src/main/AndroidManifest.xml').read_text(encoding='utf8')
g=(p/'fairy/build.gradle.kts').read_text(encoding='utf8')
r=(p/'embedded-keyboard/src/main/java/ru/govorun/keyboard/ui/KeyboardEditReview.kt').read_text(encoding='utf8')
b=(p/'embedded-keyboard/src/main/res/drawable-nodpi/google_translate_attribution.png').read_bytes()
test=[
('Qwen default persists', 'getString(ENGINE, TranslationEnginePolicy.QWEN)' in t),
('Only settings can initiate download',t.count('client.downloadModelIfNeeded(')==1 and 'LapkiTranslation.download(context)' in s),
('Only settings can delete', t.count('deleteDownloadedModel(')==1 and 'LapkiTranslation.delete(context)' in s),
('Wi-Fi default', 'getBoolean(WIFI, true)' in t and 'conditions.requireWifi()' in t),
('No English remote model', t.count('TranslateRemoteModel.Builder(')==1 and 'TranslateRemoteModel.Builder(TranslateLanguage.RUSSIAN)' in t),
('No automatic download in translation', 'downloadModelIfNeeded' not in t[t.index('fun translate('):] and 'val stopCheck = check(context)' in t),
('Selected Google path first in preflight',v.index('LapkiTranslation.google(service, style)') < v.index('val customPrompt = style?')),
('Selected Google route before batch Qwen',v.index('LapkiTranslation.google(service, option)') < v.index('return improveChunks')),
('Google route does not call direct Qwen', 'return cancel\n        }\n        if (LlmEditChunks.requiresBatch(text))' in v),
('Custom rules separate and earlier',v.index('if (option == "CUSTOM")') < v.index('if (LapkiTranslation.google(service, option))')),
('MLKit readiness separate in menu','TranslationEnginePolicy.any(' in a and 'return@let LapkiTranslation.ready()' in a),
('MLKit manual startup provider removed','MlKitInitProvider' in m and 'tools:node="remove"' in m and 'MlKit.initialize(context.applicationContext)' in t),
('IME process settings','android:process=":ime"' in m),
('Existing max/preview retained', 'MlKitTranslationPlan.plan(text, split)' in t and 'needsPreview = true' in t),
('Client close and cancellation', 'client?.let { runCatching { it.close() } }' in t and 'cancelled = true; stopCheck(); close()' in t),
('Original untouched on failed chunk', 'if (validated == null) { failed(); return@addOnCompleteListener }' in t),
('Official SDK pinned','com.google.mlkit:translate:17.0.3' in g),
('Test8 production version', 'versionCode = 53' in g and '1.1.23-test8' in g and 'ru.nanospora.fairykeyboard' in g),
('Official badge displayed adjacent result', 'R.drawable.google_translate_attribution' in r and 'addView(label(suggestion, 15f))' in r),
('Attribution badge bytes official', hashlib.sha256(b).hexdigest()=='44aab849963bc32493c1b2ff4ed9d47aea8d16cdfa12d3aaebef22feb2ba2ca9'),
]
for name,passed in test:
 print(('PASS' if passed else 'FAIL')+': '+name)
assert all(passed for _,passed in test)
print('Badge dimensions:', struct.unpack('>II',b[16:24]))
print('Badge SHA256:',hashlib.sha256(b).hexdigest())
print(len(test),'static integration gates PASS')

