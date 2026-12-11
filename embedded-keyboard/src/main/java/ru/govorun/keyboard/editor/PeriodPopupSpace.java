// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.editor;

final class PeriodPopupSpace {
    private PeriodPopupSpace() {}

    static boolean isSpacingSign(String sign) {
        if (sign.isEmpty()) return false;
        for (int i = 0; i < sign.length(); i++) {
            if (".,!?;:…".indexOf(sign.charAt(i)) < 0) return false;
        }
        return true;
    }

    static boolean shouldAppend(String sign, int before, CharSequence after) {
        if (!isSpacingSign(sign) || after == null) return false;
        int next = after.length() == 0 ? -1 : Character.codePointAt(after, 0);
        // A digit may be followed by a decimal/version separator or a time separator.
        if (sign.length() == 1 && ".,:".indexOf(sign.charAt(0)) >= 0 &&
                Character.isDigit(before) && (next < 0 || Character.isDigit(next))) return false;
        if (next < 0) return true;
        // Existing whitespace (including NBSP), punctuation and closers already separate the text.
        return Character.isLetterOrDigit(next);
    }
}
