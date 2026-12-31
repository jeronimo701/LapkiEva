from pathlib import Path
import xml.etree.ElementTree as ET,re
r=Path(__file__).resolve().parents[2]
j=r/'fairy/src/main/java/ru/nanospora/fairykeyboard'
read=lambda name:(j/name).read_text(encoding='utf8')
g=(r/'fairy/build.gradle.kts').read_text(encoding='utf8')
manifest=ET.parse(r/'fairy/src/main/AndroidManifest.xml').getroot()
ns='{http://schemas.android.com/apk/res/android}'
b,t,s,p,w,a,f,v=[read(n) for n in ['EvaTranslatorBridge.kt','LapkiTranslation.kt','LapkiTranslationSettings.kt','ComponentReleasePolicy.java','LapkiSetupWizard.kt','ComponentInstallActivity.kt','ComponentReleaseDownload.kt','FairySettings.kt']]
policy=read('TranslatorBridgePolicy.java')
checks={
 'production package/version':'applicationId = "ru.nanospora.fairykeyboard"' in g and 'versionCode = 62' in g and 'versionName = "1.1.23"' in g and 'translatepreview' not in g,
 'original cert pin':'3a37ea3125032361ce32634241611cc217f7b167369487be575abf166db62d24' in policy,
 'exact bag + translator provider':all(x in policy for x in ['ru.nanospora.evatranslator','ru.nanospora.evabag']) and '.preview' not in policy and 'translatepreview' not in policy,
 'both signature perms':all(any(x.get(ns+'name')==pkg+'.permission.TRANSLATE' for x in manifest.findall('uses-permission')) for pkg in ['ru.nanospora.evabag','ru.nanospora.evatranslator']),
 'both queries exact':all(any(x.get(ns+'authorities')==pkg+'.provider' for x in manifest.findall('queries/provider')) and any(x.get(ns+'name')==pkg for x in manifest.findall('queries/package')) for pkg in ['ru.nanospora.evabag','ru.nanospora.evatranslator']),
 'legacy model permission':any(x.get(ns+'name')=='ru.nanospora.evabag.permission.READ_MODELS' for x in manifest.findall('uses-permission')),
 'trusted IPC signer pin permission':'pm.checkSignatures(context.packageName,provider.pkg)' in b and 'hasSigningCertificate(provider.pkg,pin' in b and 'perm.packageName==provider.pkg' in b and b.count('LapkiTranslation.provider(context)!=provider')>=2,
 'old provider missing no false ready':'if(installed)"provider_missing" else "missing_provider"' in b and 'err!="provider_missing"' in b and '"provider_missing"->' in t,
 'fresh WiFi off only':'getBoolean(wifiKey(chosen),false)' in t and 'putBoolean(wifiKey(chosen),value)' in t,
 'selected no automatic fallback':'Provider.values().associateWith{Slot()}' in t and 'LapkiTranslation.selectProvider(context,option)' in s and 'provider(app)!=chosen' in t,
 'both directions entry':'"EN_TO_RU"' in t and '"RU_TO_EN"' in read('TranslationEnginePolicy.java') and 'validDirection' in policy and 'MlKitTranslationPlan.validate' in t,
 'no Google SDK':'com.google.mlkit:' not in g and not any('import com.google.mlkit' in x.read_text(encoding='utf8') for x in j.glob('*.kt')),
 'fixed repo allowlist':'EvaBag","ru.nanospora.evabag"' in p and 'EvaTranslator","ru.nanospora.evatranslator"' in p and 'https://api.github.com/repos/jeronimo701/' in p,
 'exact release asset':'expected.equals(found.url())' in p and 'draft||pre' in p and 'found!=null' in p,
 'HTTPS redirect trust':'"https".equals(u.getScheme())' in p and 'release-assets.githubusercontent.com' in p and 'u.getRawUserInfo()!=null' in p and 'instanceFollowRedirects=false' in f and 'ComponentReleasePolicy.deliveryUri(url,release)' in f,
 'size bound/digest':'bytes>release.size()||bytes>ComponentReleasePolicy.MAX_APK' in f and 'ComponentReleasePolicy.digestMatches' in f and 'MessageDigest.getInstance("SHA-256")' in f,
 'archive cert/package/version':'getPackageArchiveInfo(file.absolutePath,PackageManager.GET_SIGNING_CERTIFICATES)' in f and 'ComponentReleasePolicy.identity(info.packageName,info.versionName,signer,count,release)' in f and 'release.version().equals(version)' in p,
 'installed signature & downgrade':'presentSigner!=TranslatorBridgePolicy.CERT_SHA256' in f and 'sameOrNewer(present.longVersionCode,info.longVersionCode)' in f,
 'reverify before installer':'ComponentReleaseDownload.reverify(applicationContext,current)' in a and 'current.file' in a and 'FileProvider.getUriForFile' in a,
 'ordinary Android handoff':'Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES' in a and 'packageManager.canRequestPackageInstalls()' in a and 'Intent.ACTION_VIEW' in a and 'application/vnd.android.package-archive' in a and 'FLAG_GRANT_READ_URI_PERMISSION' in a and 'PackageInstaller' not in a,
 'nonexported install screen':any(x.get(ns+'name')=='.ComponentInstallActivity' and x.get(ns+'exported')=='false' for x in manifest.findall('application/activity')),
 'file provider restricted':any(x.get(ns+'name')=='androidx.core.content.FileProvider' and x.get(ns+'exported')=='false' and x.get(ns+'grantUriPermissions')=='true' for x in manifest.findall('application/provider')) and 'path="verified-components/"' in (r/'fairy/src/main/res/xml/component_apk_paths.xml').read_text(),
 'request install permission explicit':any(x.get(ns+'name')=='android.permission.REQUEST_INSTALL_PACKAGES' for x in manifest.findall('uses-permission')) and 'onClick=::authorizeInstall' in a,
 'explicit install from actual entry':'ComponentInstallActivity.open(this,ComponentReleasePolicy.Component.BAG)' in v and 'ComponentInstallActivity.open(context,if(provider==' in s and 'onClick=::startDownload' in a and 'onClick=::install' in a,
 'no auto download':'LapkiTranslation.download(' not in w and 'startDownload()' not in a[a.index('override fun onCreate'):a.index('private fun startDownload')],
 'state and progress':'LinearProgressIndicator(progress={percent}' in a and 'bytes<total' in a and 'Проверяем APK и подпись' in a,
 'cancel safe':'stop?.set(true)' in a and 'if(!completed)file.delete()' in f and 'if(handoff)' in a,
 'stale callback physical state':'refreshInstalled()' in a and 'installedCode>=current.code' in a and 'lifecycle.currentState.isAtLeast' in a,
 'download host controls no token leakage':'ReleaseFailure' in f and 'Не удалось подтвердить загрузку. Проверьте сеть' in a,
 'same keyboard controls':'LapkiSpeechModelsSettings(context' in w and 'LapkiTranslationSettings(context)' in w and 'VoiceMarkSettings()' in w,
}
assert all(checks.values()),[k for k,v in checks.items() if not v]
print('PRODUCTION ENTRY PASS',len(checks),'source gates')

