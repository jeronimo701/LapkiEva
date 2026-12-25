// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.editor;

public final class SelectionWrapPolicy {
    public static final int MAX_SELECTION = 16000;
    public static final int MAX_PART = 64;
    public static final int MAX_PAIRS = 24;
    private SelectionWrapPolicy() {}
    public static boolean validPart(String s) {
        if (s == null || s.length() > MAX_PART) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (++i == s.length() || !Character.isLowSurrogate(s.charAt(i))) return false;
            } else if (Character.isLowSurrogate(c) || (Character.isISOControl(c) && c != '\n' && c != '\t'))
                return false;
        }
        return true;
    }
    public static boolean validPair(String prefix, String suffix) {
        return validPart(prefix) && validPart(suffix) && (!prefix.isEmpty() || !suffix.isEmpty());
    }
    public static boolean sameRange(int a, int b, int c, int d) {
        return a >= 0 && b >= 0 && a != b && (a == c && b == d || a == d && b == c);
    }
    public static boolean validSelection(int start, int end, String text) {
        return start >= 0 && end >= 0 && text != null && text.length() > 0 &&
            text.length() <= MAX_SELECTION && Math.abs((long) end - start) == text.length() &&
            !Character.isLowSurrogate(text.charAt(0)) && !Character.isHighSurrogate(text.charAt(text.length()-1));
    }
    public static String wrapped(String prefix, String selected, String suffix) {
        if (!validPair(prefix, suffix) || selected == null || selected.isEmpty() || selected.length() > MAX_SELECTION)
            return null;
        return prefix + selected + suffix;
    }
}
