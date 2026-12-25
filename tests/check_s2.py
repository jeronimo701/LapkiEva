import pathlib as P,hashlib,zipfile,re,xml.etree.ElementTree as E
root=P.Path(__file__).resolve().parents[1];m=root/'embedded-keyboard/src/main';j=m/'java/ru/govorun/keyboard';names={'catalogue-v2.bin':(9389601,'a21a0bb28444c6cc3dd899346f4658b2b81b61fcb81ab64408aef5c135dc5bab'),'model.gguf':(15407808,'854b1c41252e898b49d622b6a50d608d8d0c42841ffea99886df186d0a93b590'),'tokenizer.model':(497253,'375e171c945dc3d6f3734a7c3d905b5280e47c4762852dd9e21be0f6c0cce29f')}
count=0
for name,(size,sha) in names.items():
 p=m/'assets/prefix-ranker/govorun-ru-s2-q8'/name
 assert p.stat().st_size==size;assert hashlib.file_digest(p.open('rb'),'sha256').hexdigest()==sha;count+=2
manifest=E.parse(m/'AndroidManifest.xml').getroot();ns='{http://schemas.android.com/apk/res/android}'
service=next(a for a in manifest.findall('application/service') if a.get(ns+'name')=='ru.govorun.keyboard.suggestions.LapkiNextWordService')
assert service.get(ns+'exported')=='false';assert service.get(ns+'process')==':lapki_nextword';count+=2
model=(j/'suggestions/LapkiNextWordModel.kt').read_text()
assert 'message.sendingUid == Process.myUid()' in model and 'words.takeLast(3)' in model;count+=2
assert 'System.loadLibrary("govorun_prefix_lab")' in model and not re.search(r'HttpURLConnection|https?://|Log\.',model);count+=2
worker=(j/'suggestions/TypedSuggestionWorker.kt').read_text()
assert 'prefix.isEmpty() && !textContext.lookup' in worker and 'generation.get() == request' in worker;count+=2
caller=(j/'suggestions/KeyboardCandidateSelection.kt').read_text()
assert 'neuralAllowed = !privateMode && !password && !revise && !lookup && !voice.active' in caller;count+=1
cmd=(j/'editor/KeyboardTextEditCommands.kt').read_text();assert cmd.index('typedSuggestions.setNeuralPaused(true)')<cmd.index('textImprovement.value.click(style');count+=1
assert 'setNeuralVisible(false)' in (j/'KeyboardService.kt').read_text();count+=1
assert 'packaging.jniLibs.useLegacyPackaging = true' in (root/'fairy/build.gradle.kts').read_text();count+=1
print(f'PASS {count} pinned asset, privacy, process, lifecycle and existing-editor structural checks')
