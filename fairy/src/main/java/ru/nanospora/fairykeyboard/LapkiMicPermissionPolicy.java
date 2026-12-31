// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

final class LapkiMicPermissionPolicy {
    enum Next { GRANTED, REQUEST, EXPLAIN, SETTINGS }
    static Next next(boolean granted, boolean rationale, boolean asked) {
        if (granted) return Next.GRANTED;
        if (rationale) return Next.EXPLAIN;
        return asked ? Next.SETTINGS : Next.REQUEST;
    }
    // A cancelled/interrupted request has no definitive permission outcome.
    static boolean afterResult(boolean asked, boolean resultPresent, boolean granted) {
        return granted ? false : resultPresent || asked;
    }
    private LapkiMicPermissionPolicy() {}
}
