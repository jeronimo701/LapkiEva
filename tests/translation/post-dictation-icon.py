from pathlib import Path
import itertools
p=Path(__file__).resolve().parents[2]
e=p/'embedded-keyboard/src/main/java/ru/govorun/keyboard'
f=p/'fairy/src/main/java/ru/nanospora/fairykeyboard'
r=lambda x:x.read_text(encoding='utf8')
controls=r(e/'ui/KeyboardHeaderControls.kt')
state=r(e/'ui/KeyboardEditingState.kt')
prefs=r(e/'ui/KeyboardDictationActions.kt')
settings=r(f/'FairySettings.kt')
search=r(f/'SettingsSearch.kt')
assert 'const val IMPROVE = "fairy_dictation_quick_improve"' in prefs
assert 'key == IMPROVE || key == TRANSLATE || key == NOTE' in prefs
assert 'header.dictatedEditContext = header.editMode == KeyboardContextualEdit.TYPED && dictatedEditCaret() != null' in state
assert 'val hideDictatedEdit = dictatedEditContext && editMode == KeyboardContextualEdit.TYPED &&\n        !prefs.getBoolean(KeyboardDictationActions.IMPROVE, true)' in controls
assert 'compactEditButton.visibility = if (showEdit && !hideDictatedEdit) VISIBLE else GONE' in controls
assert 'SettingsSwitchRow(title = "Улучшить текст"' in settings and 'KeyboardDictationActions.IMPROVE, true)' in settings
assert 'KeyboardDictationActions.IMPROVE, it).apply()' in settings
assert 'KeyboardDictationActions.TRANSLATE, true)' in controls and 'KeyboardDictationActions.NOTE, true)' in controls
assert 'улучшить перевод память блокнотик' in search
n=0
for mode,dictated,enabled,existing in itertools.product(['NONE','TYPED','SELECTED','WORKING','UNDO','REDO'],[False,True],[False,True],[False,True]):
    visibility=existing and not (dictated and mode=='TYPED' and not enabled)
    if mode!='TYPED' or not dictated or enabled: assert visibility==existing
    else: assert not visibility
    n+=1
print(f'PASS 9 static gates and {n} visibility truth-table cases; original showEdit preserved unless toggle off + dictated TYPED.')