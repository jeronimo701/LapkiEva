"""Host source integration and geometry proxy for optional floating keyboard command."""
from pathlib import Path
from math import floor
root=Path(__file__).resolve().parents[2]
K=root/"embedded-keyboard/src/main/java/ru/govorun/keyboard"
def read(r):return (K/r).read_text(encoding="utf-8")
header,presentation,controls,bar,settings,host,current=[read(r) for r in ["EmbeddedKeyboardHeader.kt","ui/KeyboardHeaderPresentation.kt","ui/KeyboardHeaderControls.kt","KeyboardCommandBar.kt","ui/KeyboardToolbarSettings.kt","ui/FloatingKeyboardHost.kt","ui/KeyboardInputView.kt"]]
assert "floatingKeysButton" not in header+presentation+controls
assert "floatingKeysSlot" not in header+presentation+controls
assert " - headerActionWidth" in header and "birdX(widthUnits) - quickPasteButton.measuredWidth / u" in presentation
assert "FLOATING_KEYS(R.string.keyboard_command_floating_keys, R.drawable.ic_keyboard_float)" in bar
assert "KeyboardCommand.FLOATING_KEYS.name)" in bar.split("hiddenByDefault = setOf(",1)[1].split("private fun scoped",1)[0]
assert "KeyboardCommand.FLOATING_KEYS to floatingKeysButton" in bar
assert "if (active) R.drawable.ic_keyboard_dock else R.drawable.ic_keyboard_float" in bar
assert "toggleFloatingKeys()" in bar and "floatingKeysActive()" in bar
assert "if (active) palette.accent else palette.muted" in bar
assert "KeyboardCommand.FLOATING_KEYS ->" in settings and "layout.show(command)" in settings
assert "onCommandPanel" in header and "!onCommandPanel" in header
assert "toggleFloatingKeys={ floatingKeys?.toggle() }" in current
assert "ime.header.floatingKeysActive = show" in host and "FloatingKeyControls(context, ::toggle" in host
assert "prefs.edit().putBoolean(floatPositionKey, enabled).apply()" in host
assert "hiddenByDefault - savedKeys.toSet()" in bar
assert "hidden = hidden - command.name" in bar and "hidden = hidden + command.name" in bar
def rnd(v):return floor(v+0.5)
n=0
for wdp in range(272,1025,4):
    for scale in (1,1.25,1.5,1.75,2,2.625,3,3.5):
        w=rnd(wdp*scale); s=rnd(44*scale); edge=rnd(scale)
        for actions in range(4):
            for paste in (False,True):
                middle=w-2*(edge+s)-actions*s
                assert middle>=0
                quick=min(s,middle) if paste else 0
                intervals=[(edge,edge+s),(edge+s,edge+s+actions*s),(edge+s+actions*s,w-edge-s-quick),(w-edge-s-quick,w-edge-s),(w-edge-s,w-edge)]
                for mirror in (False,True):
                    spans=sorted((w-b,w-a) if mirror else (a,b) for a,b in intervals if a<b)
                    assert all(0<=a<b<=w for a,b in spans)
                    assert all(a[1]<=b[0] for a,b in zip(spans,spans[1:]))
                    n+=1
print(f"PASS {n} full-toolbar geometry proxy cases and 16 source integration checks")