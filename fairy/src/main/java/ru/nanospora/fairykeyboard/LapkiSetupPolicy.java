// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

/** Deterministic navigation; only the wizard's own progress is changed. */
final class LapkiSetupPolicy {
    static final int LAST = 5;
    static int normalize(int step) { return Math.min(LAST, Math.max(0, step)); }
    static int next(int step) { return Math.min(LAST, normalize(step)+1); }
    static int back(int step) { return Math.max(0, normalize(step)-1); }
    static boolean autoOpen(boolean freshInstall, boolean seen, boolean active, boolean directEntry) {
        return !directEntry && (active || (freshInstall && !seen));
    }
    private LapkiSetupPolicy() {}
}
