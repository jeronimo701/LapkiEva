from pathlib import Path
r=Path(__file__).resolve().parents[2]
j=r/'fairy/src/main/java/ru/nanospora/fairykeyboard'
read=lambda n:(j/n).read_text(encoding='utf8')
s=read('FairySettings.kt');w=read('LapkiSetupWizard.kt');b=read('EvaBagRelease.kt');p=read('EvaBagReleasePolicy.java');m=read('LapkiSpeechModelsSettings.kt')
checks={
 'fresh launch only or resume': 'wizard.shouldOpen(entry!=null)' in s and 'info.firstInstallTime == info.lastUpdateTime' in w,
 'resume manual': 'wizardStep=wizard.step();wizard.open();wizardOpen=true' in s,
 'step persists': 'wizard.move(wizardStep)' in s and 'putInt("step"' in w,
 'back and skip': 'wizardBack' in s and '::wizardNext, ::wizardNext' in s and 'Text("Пропустить")' in w,
 'completion resets step only': 'putBoolean("completed",true).putInt("step",0)' in w,
 'no app setting reset': 'clear()' not in w,
 'all six steps': all(x in w for x in ['0 ->','1 ->','2 ->','3 ->','4 ->','5 ->']),
 'persistent footer': w.index('Text("Проверить клавиатуру")')>w.index('5 ->') and 'focus.requestFocus();keyboard?.show()' in w and 'trial by rememberSaveable' in w,
 'settings accessible': 'HomeMenu({ open(it) }, ::showWizard)' in s and 'onClick=showWizard' in s,
 'native permission not combined': 'LapkiMicPermissionActivity.open(this)' in s and 'requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),43)' in s,
 'no mic recording': 'AudioRecord' not in w and 'startRecording' not in w,
 'storage manual only': 'fun choose(useLocal:Boolean)' in w and 'SharedGiga.useLocalSpeech(app,useLocal)' in w,
 'show space': 'app.filesDir.usableSpace' in w,
 'existing provider default': 'SharedGiga.useLocalSpeech(app)' in w and 'SharedGiga.providerInstalled(app)' in w,
 'block storage while active': 'SpeechDownloadWork.states.value.active' in w and 'LapkiSpeechDownload.active(app)>=0' in w,
 'model controls shared': 'LapkiSpeechModelsSettings(context,bagAvailability,directTextStatus,downloadBag,wizardMode=true)' in w,
 'no automatic wizard migration': 'if(!wizardMode && next.isNotEmpty())' in m,
 'RNNT before CTC': m.index('0->chooseRow(rnntPack)')<m.index('if(wizardMode)SettingsCells(1){chooseRow(ctc)}'),
 'translation controls shared': 'LapkiTranslationSettings(context)' in w,
 'Qwen opens Bag': 'getLaunchIntentForPackage("ru.nanospora.evabag")' in w and 'FairyModelLink.openModelSettings(context)' not in w,
 'IT in selected storage': 'else if(wizardMode&&!local)openBag() else download(itPatch)' in m and 'Открыть IT-патч в Мешочке' in m,
 'appearance existing sections': 'SetupActivity.Section.APPEARANCE' in w and 'SetupActivity.Section.THEME' in w,
 'explicit verified installer': 'ComponentInstallActivity.open(this,ComponentReleasePolicy.Component.BAG)' in s,
 'Android permission': 'REQUEST_INSTALL_PACKAGES' in (r/'fairy/src/main/AndroidManifest.xml').read_text(encoding='utf8'),
 'no auto download by wizard': 'LapkiTranslation.download(' not in w and 'LapkiSpeechDownloadService.start(' not in w,
 'network only on explicit action': 'ComponentInstallActivity.open(this,ComponentReleasePolicy.Component.BAG)' in s and 'downloadBag:()->Unit' in w
}
assert all(checks.values()),[k for k,v in checks.items() if not v]
print('SETUP_ENTRY PASS',len(checks),'source gates')
