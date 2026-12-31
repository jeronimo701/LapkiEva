package ru.nanospora.fairykeyboard;
/** Availability is about a complete, readable model, not merely an installed provider/runtime. */
final class TextEditModelPolicy {
    static boolean neural(boolean direct, boolean shadow) { return direct || shadow; }
    static boolean any(boolean direct, boolean shadow, boolean personal) { return personal || neural(direct, shadow); }
    static boolean style(boolean direct, boolean shadow, boolean personal, boolean localRules, boolean directOnly) {
        if (localRules) return personal;
        return directOnly ? direct : neural(direct, shadow);
    }
    private TextEditModelPolicy() {}
}
