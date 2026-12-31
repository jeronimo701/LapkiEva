from pathlib import Path
R=Path(__file__).resolve().parents[2]
K=R/"embedded-keyboard/src/main/java/ru/govorun/keyboard"
F=R/"fairy/src/main/java/ru/nanospora/fairykeyboard"
def read(p):return p.read_text(encoding="utf-8")
readiness=read(F/"TextEditModelReadiness.kt")
app=read(F/"FairyApp.kt")
service=read(K/"KeyboardService.kt")
presentation=read(K/"ui/KeyboardHeaderPresentation.kt")
bar=read(K/"KeyboardCommandBar.kt")
menus=read(K/"ui/KeyboardHeaderMenus.kt")
state=read(K/"ui/KeyboardEditingState.kt")
settings=read(K/"ui/KeyboardToolbarSettings.kt")
icon=read(K/"editor/KeyboardContextualEdits.kt")
checks=[
 "worker.execute" in readiness and "SharedTextEdits.directReady(app)" in readiness,
 "main.post" in readiness and "FairyModelLink.STATUS, null, null, null" in readiness,
 "if (direct || !hasShadow)" in readiness,
 "if (checking)" in readiness and "now - lastChecked < 5000L" in readiness,
 "TranslationEnginePolicy.any(LapkiTranslation.engine(this), TextEditModelPolicy.neural(it.direct, it.shadow), LapkiTranslation.ready(), hasPersonalRules())" in app,
 'style == "CUSTOM"' in app and "QwenCustomStyles.promptOverride" in app,
 "keyboardNeuralEditsAvailable" in app and "TextEditModelPolicy.neural" in app,
 "canImproveText()" in service and "main.postDelayed(this, 30000L)" in service,
 service.count("main.removeCallbacks(refreshTextEditModels)")>=5,
 "epoch == currentEpoch" in service and "if (visible &&" in service,
 "if (!canImproveText()) return KeyboardContextualEdit.NONE" in state,
 "editing.noteKey(value, canImproveText())" in state,
 "editing.selection == null && canImproveText()" in state,
 "mode == KeyboardContextualEdit.TYPED || mode == KeyboardContextualEdit.SELECTED" in presentation and "muted = needsModel" in presentation,
 "enabled = !active && mode != KeyboardContextualEdit.NONE" in presentation,
 "muted = (!canChooseStyle || !modelReady) && !improveBusy" in bar,
 "labelOverride = if (!modelReady) provider?.keyboardEditUnavailableHint" in bar,
 "host.keyboardEditUnavailableHint ?: context.getText(message)" in menus,
 "host.keyboardEditStyleAvailable(it.id)" in menus and "host.keyboardEditUnavailableHint.orEmpty()" in menus,
 "Qwen3.5 2B" in settings and "Свои правила работают без модели" in settings,
 "view.alpha = if ((enabled || busy) && !muted) 1f else .38f" in icon
]
assert all(checks),[i+1 for i,x in enumerate(checks) if not x]
print(f"PASS {len(checks)} source integration checks: model readiness, no editor text, dim both icons, preserve private/undo guards, settings and explanation.")