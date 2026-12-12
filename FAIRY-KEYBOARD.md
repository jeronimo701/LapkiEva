# Лапки Евы
Local development fork at Govorun v2.2.57 (f4c789672bc659eb02a9612c8e721d5b7d2360c6).
Gradle :fairy includes the embedded keyboard, UI primitives and native swipe dependencies, not Govorun's account, billing, server or updater. The Fairy manifest requests microphone only for deliberate dictation and local companion binding, and explicitly initiated model downloads. It does not request accessibility permissions.
Run the Gradle wrapper :fairy:assembleDebug from the project root. Android SDK 37.1, NDK 28.2.13676358, Rust aarch64-linux-android and Python are required. Retain the keyboard GPL-3.0-only and third-party notices and ship corresponding sources before any distribution. Audit dependency/model licenses at the pinned tag.
Defaults: 12 dp bottom offset (0 to 40 dp); optional period hold symbols, Space-triggered custom replacements, and opt-in BlackBerry editing mode instead of swipe typing. Two-finger motion sends page keys to a supporting editor, not arbitrary system touch events.
Dictation can use a ready GigaAM v4 model from EvaBag or an explicitly downloaded/imported local copy; recognition uses the installed model offline. Companion actions remain optional.

Keyboard -> signed EvaShadow 2.0.3 companion -> existing local models and existing Memory provider. Same signing identity required across the two packages. No model files offered to clients. Remember submits selected text or the last verified dictation only; it never rewrites the field or opens note history. The old overlay is not disabled; test coexistence separately.
