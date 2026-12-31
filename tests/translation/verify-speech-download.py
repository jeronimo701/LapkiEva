from pathlib import Path
import hashlib,json,xml.etree.ElementTree as ET
o=Path(__file__).resolve().parents[2]
f=o/'fairy/src/main/java/ru/nanospora/fairykeyboard'
s=(f/'LapkiSpeechDownloadService.kt').read_text(encoding='utf8')
u=(f/'LapkiSpeechModelsSettings.kt').read_text(encoding='utf8')
d=(f/'LapkiSpeechDownload.java').read_text(encoding='utf8')
m=ET.parse(o/'fairy/src/main/AndroidManifest.xml').getroot()
ns='{http://schemas.android.com/apk/res/android}'
service=next(x for x in m.findall('application/service') if x.get(ns+'name')=='.LapkiSpeechDownloadService')
permissions={x.get(ns+'name') for x in m.findall('uses-permission')}
checks={
 'exact version base':'versionCode = 53' in (o/'fairy/build.gradle.kts').read_text(encoding='utf8'),
 'manifest isolated ime dataSync':all(service.get(ns+k)==v for k,v in {'process':':ime','exported':'false','stopWithTask':'false','foregroundServiceType':'dataSync'}.items()),
 'runtime and FGS permission':{'android.permission.FOREGROUND_SERVICE','android.permission.FOREGROUND_SERVICE_DATA_SYNC','android.permission.POST_NOTIFICATIONS'}<=permissions,
 'explicit visible activity only':'context !is Activity' in s and s.count('startForegroundService(')==1,
 'non-sticky service/no boot': 'START_NOT_STICKY' in s and 'BOOT_COMPLETED' not in s,
 'notification cancel exact token':'PendingIntent.getService' in s and 'putExtra(TOKEN, state.token)' in s and 'SpeechDownloadWork.cancel(token)' in s,
 'timeout stop':'override fun onTimeout(startId: Int, fgsType: Int)' in s and 'stopForeground(STOP_FOREGROUND_REMOVE)' in s,
 'no wake lock/exemption':not any(x in s for x in ['WakeLock','REQUEST_IGNORE_BATTERY_OPTIMIZATIONS']),
 'same CTC zip validation':'LapkiSpeechDownload.start(app, speech, replace)' in s and 'LapkiLocalSpeechStore.install(app, speech, uri, stop' in s,
 'same RNNT verified downloader':'LapkiRnntStore.download(app, model, stop' in s and 'LapkiRnntStore.available(app, LapkiRnntStore.BASE_ID)' in s,
 'transport stage vs verification':'Проверка и распаковка' in s and 'stage.percent()' in s and 'setProgress(100, state.percent ?: 0, state.percent == null)' in s,
 'pending CTC manual resume':'fun resumeSaved()' in u and 'onClick=::resumeSaved' in u and 'old != resumeId' in s,
 'no download owned by screen':'LapkiSpeechDownload.start(' not in u and 'LapkiRnntStore.download(' not in u and 'LaunchedEffect(dmId)' not in u,
 'screen observes foreground state':'SpeechDownloadWork.states.collectAsState()' in u and 'val operation=active!=null||background.active' in u,
 'notification permission on explicit action':'promptForProgressNotification()' in u and 'ActivityResultContracts.RequestPermission()' in u and 'permissionPrefs.getBoolean("asked",false)' in u,
 'existing network restrictions retained':'.setAllowedOverRoaming(false)' in d and 'VISIBILITY_VISIBLE' in d,
 'history marker, no auto restart':'takeInterrupted(' in s and 'Повторите её вручную' in s and 'journal(app).edit().remove("active_title")' in s,
 'central permissions status and explicit request': 'Разрешить недостающие' in (f/'FairySettings.kt').read_text(encoding='utf8'),
}
for k,v in checks.items(): print(('PASS ' if v else 'FAIL ')+k)
assert all(checks.values())
print(len(checks),'static integration checks PASS')

