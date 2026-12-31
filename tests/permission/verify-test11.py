from pathlib import Path
import xml.etree.ElementTree as ET
r=Path(__file__).resolve().parents[2]
m=r/'fairy/src/main'
j=m/'java/ru/nanospora/fairykeyboard'
a=(j/'LapkiMicPermissionActivity.kt').read_text(encoding='utf8')
v=(j/'FairyVoice.kt').read_text(encoding='utf8')
s=(j/'FairySettings.kt').read_text(encoding='utf8')
start=v[v.index('override fun start('):v.index('val size = AudioRecord')]
root=ET.parse(m/'AndroidManifest.xml').getroot()
ns='{http://schemas.android.com/apk/res/android}'
acts=[x for x in root.findall('application/activity') if x.get(ns+'name')=='.LapkiMicPermissionActivity']
assert len(acts)==1; x=acts[0]
checks={
 "only mic declared in request": 'requestPermissions(arrayOf(PERMISSION), REQUEST_MIC)' in a and 'POST_NOTIFICATIONS' not in a,
 "nonexported": x.get(ns+'exported')=='false',
 "same ime process": x.get(ns+'process')==':ime',
 "no public filters": not x.findall('intent-filter'),
 "retains runtime callback": x.get(ns+'noHistory')!='true',
 "no recents": x.get(ns+'excludeFromRecents')=='true',
 "dedicated task": x.get(ns+'taskAffinity')=='${applicationId}.micpermission',
 "privacy before launch": start.index('!visible || active')<start.index('LapkiMicPermissionActivity.open(service)') and 'IME_FLAG_NO_PERSONALIZED_LEARNING' in start,
 "explicit tap only": 'trigger == DictationTrigger.TAP && fixture == null' in start,
 "permission gate before recording/model": start.index('LapkiMicPermissionActivity.open(service)')<start.index('LapkiRnntStore.localAny(service)'),
 "missing permission branch exits": 'return\n        }\n        LapkiMicPermissionActivity.clearIfGranted(service)' in start,
 "duplicate prevention": 'activityActive || launchAt?.let' in a and 'activityActive = false' in a,
 "explicit settings confirm": 'setPositiveButton(if (settings) "Настройки Android"' in a,
 "no recording in permission Activity": all(q not in a for q in ['AudioRecord','startRecording(', 'FairyVoice(']),
 "system rationale": 'shouldShowRequestPermissionRationale(PERMISSION)' in a,
 "re-evaluate grant": 'checkSelfPermission(PERMISSION)' in a and 'clearIfGranted' in start,
 "rotation preserves pending": 'if (requesting) return' in a and 'outState.putBoolean("requesting", requesting)' in a,
 "settings callback shares state": 'LapkiMicPermissionActivity.observeResult(this, permissions, results)' in s,
 "finish after callback": 'finishWithHint("Микрофон разрешён.' in a,
 "no model download changed": 'LapkiSpeechDownloadService' in (m/'AndroidManifest.xml').read_text(encoding='utf8'),
}
assert all(checks.values()),[k for k,val in checks.items() if not val]
print('MIC_PERMISSION_ENTRY PASS',len(checks),'source gates')
