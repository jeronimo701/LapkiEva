// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.editor;

/** Only an evidenced, isolated one-shot Shift inside a lower-case Russian tap word. */
public final class AccidentalShiftPolicy {
    private AccidentalShiftPolicy() {}
    public static String normalize(String word, int shiftIndex, boolean enabled, boolean protectedSpelling) {
        return normalize(word, shiftIndex, enabled, protectedSpelling, false);
    }
    public static String normalize(String word, int shiftIndex, boolean enabled, boolean protectedSpelling, boolean automaticInitial) {
        if (!enabled || protectedSpelling || word == null || word.length() < 4 || word.length() > 64 ||
                shiftIndex < 2 || shiftIndex >= word.length() - 1) return word;
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (i == shiftIndex) {
                if (!(c >= '\u0410' && c <= '\u042f' || c == '\u0401')) return word;
            } else if (i == 0 && automaticInitial && (c >= '\u0410' && c <= '\u042f' || c == '\u0401')) {
                // This capital is separately evidenced as automatic and remains unchanged.
            } else if (!(c >= '\u0430' && c <= '\u044f' || c == '\u0451')) return word;
        }
        return word.substring(0, shiftIndex) + Character.toLowerCase(word.charAt(shiftIndex)) + word.substring(shiftIndex + 1);
    }
    public static boolean ordinaryContext(CharSequence before, boolean reachesStart) {
        if (before == null || before.length() == 0) return reachesStart;
        // Require a true word start and fail closed on apparent code, web addresses or paths.
        char last = before.charAt(before.length() - 1);
        if (!Character.isWhitespace(last) && last != '(' && last != '«' && last != '„' && last != '"') return false;
        String line = before.toString();
        // Keep typed Cyrillic inside an open Markdown fence literal as well.
        String fence = Character.toString((char)96).repeat(3);
        int fences = 0;
        for (int pos = line.indexOf(fence); pos >= 0; pos = line.indexOf(fence, pos + 3)) fences++;
        if ((fences & 1) != 0) return false;
        int newline = Math.max(line.lastIndexOf('\n'), line.lastIndexOf('\r'));
        line = line.substring(newline + 1);
        return line.indexOf((char) 96) < 0 && !line.contains("://") && !line.contains("@") &&
                !line.contains(" = ") && !line.contains("::") && !line.contains("\\") &&
                !line.contains("{") && !line.contains("}") && !line.contains("<") && !line.contains(">");
    }
}
