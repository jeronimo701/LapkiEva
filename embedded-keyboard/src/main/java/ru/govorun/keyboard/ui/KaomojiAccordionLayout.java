// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class KaomojiAccordionLayout {
    static final int COLUMNS = 4;
    static final class Cell {
        final int group, item;
        final float left, top, right, bottom;
        Cell(int group, int item, float left, float top, float right, float bottom) {
            this.group = group; this.item = item; this.left = left; this.top = top; this.right = right; this.bottom = bottom;
        }
    }
    static final class Result {
        final List<Cell> cells;
        final float limit, offset;
        Result(List<Cell> cells, float limit, float offset) {
            this.cells = cells; this.limit = limit; this.offset = offset;
        }
    }
    static Result layout(int[] groupSizes, Set<Integer> collapsed, float width, float height,
                         float headerHeight, float rowHeight, float offset) {
        float contentHeight = 0;
        for (int i = 0; i < groupSizes.length; i++) {
            contentHeight += headerHeight;
            if (!collapsed.contains(i)) contentHeight += ((groupSizes[i] + COLUMNS - 1) / COLUMNS) * rowHeight;
        }
        float limit = Math.max(0, contentHeight - height);
        float actual = Math.max(0, Math.min(limit, offset));
        List<Cell> cells = new ArrayList<>();
        float y = -actual;
        float cellWidth = width / COLUMNS;
        for (int g = 0; g < groupSizes.length; g++) {
            if (y < height && y + headerHeight > 0) cells.add(new Cell(g, -1, 0, y, width, y + headerHeight));
            y += headerHeight;
            if (collapsed.contains(g)) continue;
            for (int i = 0; i < groupSizes[g]; i += COLUMNS) {
                if (y < height && y + rowHeight > 0) {
                    for (int col = 0; col < COLUMNS && i + col < groupSizes[g]; col++) {
                        cells.add(new Cell(g, i + col, col * cellWidth, y, (col + 1) * cellWidth, y + rowHeight));
                    }
                }
                y += rowHeight;
            }
        }
        return new Result(cells, limit, actual);
    }
    interface Measure { float width(String text); }
    static final class TextPlan {
        final String[] lines;
        final float scale;
        TextPlan(String[] lines, float scale) { this.lines = lines; this.scale = scale; }
    }
    // Prefer preserving the face on one line; wrap at natural whitespace only if it improves legibility.
    static TextPlan fit(String text, float width, float height, float lineHeight, Measure measure) {
        float full = measure.width(text);
        float single = Math.min(1, Math.min(width / Math.max(1, full), height / Math.max(1, lineHeight)));
        if (single >= .8f) return new TextPlan(new String[] { text }, single);
        String[] best = new String[] { text };
        float bestScale = single;
        for (int i = 1; i + 1 < text.length(); i++) {
            if (!Character.isWhitespace(text.charAt(i)) && !Character.isSpaceChar(text.charAt(i))) continue;
            String a = text.substring(0, i).trim(), b = text.substring(i + 1).trim();
            if (a.isEmpty() || b.isEmpty()) continue;
            float widest = Math.max(measure.width(a), measure.width(b));
            float s = Math.min(1, Math.min(width / Math.max(1, widest), height / Math.max(1, 2 * lineHeight)));
            if (s > bestScale + .05f) { best = new String[] { a, b }; bestScale = s; }
        }
        // A few elaborate faces contain no natural spaces. On a narrow foldable screen
        // keep the four columns, but split the drawn face at grapheme boundaries if necessary.
        if (bestScale < .75f) {
            java.text.BreakIterator breaker = java.text.BreakIterator.getCharacterInstance(java.util.Locale.ROOT);
            breaker.setText(text);
            for (int i = breaker.first(); (i = breaker.next()) != java.text.BreakIterator.DONE;) {
                if (i <= 0 || i >= text.length()) continue;
                String a = text.substring(0, i), b = text.substring(i);
                float widest = Math.max(measure.width(a), measure.width(b));
                float s = Math.min(1, Math.min(width / Math.max(1, widest), height / Math.max(1, 2 * lineHeight)));
                if (s > bestScale + .05f) { best = new String[] { a, b }; bestScale = s; }
            }
        }
        return new TextPlan(best, bestScale);
    }
}
