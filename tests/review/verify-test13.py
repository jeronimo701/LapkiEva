from pathlib import Path
import re,subprocess,zipfile
r=Path(__file__).resolve().parents[2]
j=r/'embedded-keyboard/src/main/java/ru/govorun/keyboard'
f=j/'ui/KeyboardEditReview.kt'
s=f.read_text(encoding='utf8')
checks={
 'actual review entry': 'KeyboardEditReview.show(' in (j/'KeyboardService.kt').read_text(encoding='utf8'),
 'uniform button shape': 'cornerRadius = dp(100).toFloat()' in s,
 'clear OEM tint': 'backgroundTintList = null' in s and 'stateListAnimator = null' in s,
 'no force dark override': 'isForceDarkAllowed = false' in s,
 'theme colors': 'ReviewActionColors.choose(p.key, p.special, p.accent, p.text, p.onAccent, p.muted, apply)' in s,
 'state colors': 'ColorStateList(arrayOf(disabled,intArrayOf()),intArrayOf(style.disabledInk(),style.ink()))' in s,
 'bounded ripple': 'RippleDrawable(' in s and 'content,pill(Color.WHITE)' in s,
 'focus stroke': 'addState(focused, pill(style.fill(),style.ink(),dp(2)))' in s,
 'button semantics': 'Button(ctx)' in s and 'isFocusable = true' in s,
 'touch min': 'minHeight = dp(48); minimumHeight = dp(48)' in s,
 'gap': 'val gap = dp(8)' in s and 'marginStart=gap' in s and 'topMargin=gap' in s,
 'adaptive screen font': 'TypedValue.COMPLEX_UNIT_SP' in s and 'actionPaint.measureText(ctx.getString' in s and 'ReviewActionColors.stack(w - dp(32)' in s,
 'stack': 'if(stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL' in s,
 'weights equal': s.count('LinearLayout.LayoutParams(0,-1,1f)')==2,
 'no clipping': 'isSingleLine = false' in s and 'maxLines = Int.MAX_VALUE' in s,
 'spacing after drawable': s.index('setPaddingRelative(actionPadding')>s.index('background = RippleDrawable('),
 'normal capitalization': 'isAllCaps = false' in s,
 'click unchanged': 'accepted = apply; popup.dismiss()' in s and 'popup.setOnDismissListener { reply(accepted) }' in s,
 'original popup no editor focus change': 'PopupWindow(column, w, h, false)' in s,
 'wizard reuses voice-mark picker': 'VoiceMarkSettings()' in (r/'fairy/src/main/java/ru/nanospora/fairykeyboard/LapkiSetupWizard.kt').read_text(encoding='utf8'),
 'attribution section present': 'googleTranslation' in s and 'google_translate_attribution' in s,
 'popup lifecycle': 'popup.setOnDismissListener' in s,
}
assert all(checks.values()),[k for k,v in checks.items() if not v]
print('REVIEW_ACTION_ENTRY PASS',len(checks),'source gates')
theme=(j/'ui/KeyboardStarterTheme.kt').read_text(encoding='utf8')
palettes=[]
for block in re.findall(r'Palette\((.*?)\n\s*\)',theme,re.S):
 vals=[]
 for prop in ['key','special','accent','text','onAccent','muted']:
  m=re.search(r'\b'+prop+r' = 0x([0-9A-Fa-f]{8})',block)
  if not m:break
  vals.append(m.group(1))
 if len(vals)==6:palettes.append(','.join(vals))
assert len(palettes)>=14,len(palettes)
import tempfile,os
jdk=Path(os.environ['JAVA_HOME'])/'bin' if 'JAVA_HOME' in os.environ else None
java=str(jdk/'java') if jdk else 'java';javac=str(jdk/'javac') if jdk else 'javac'
with tempfile.TemporaryDirectory(prefix='lapki-review-') as out:
 subprocess.run([javac,'-encoding','UTF-8','-d',out,str(j/'ui/ReviewActionColors.java'),str(r/'tests/review/ReviewActionColorsTest.java')],check=True)
 subprocess.run([java,'-cp',out,'ru.govorun.keyboard.ui.ReviewActionColorsTest',*palettes],check=True)
