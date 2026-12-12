// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui;

/** Reserves symmetric space around a centered toggle so it never jumps when opened. */
final class LowerToolsGeometry {
    static final int LEFT = 0, CENTER = 1, RIGHT = 2, BUTTON_UNITS = 4;
    final int cellWidth;
    final int disclosureSlot;
    private final int origin;
    private final int disclosureUnits;
    private final int[] toolUnits;
    private final int[] toolStarts;

    LowerToolsGeometry(int available, int desiredCell, int items, int alignment) {
        this(available, desiredCell, uniform(items), alignment);
    }

    private static int[] uniform(int items) {
        int[] widths = new int[items];
        java.util.Arrays.fill(widths, BUTTON_UNITS);
        return widths;
    }

    LowerToolsGeometry(int available, int desiredCell, int[] widths, int alignment) {
        toolUnits = widths.clone();
        toolStarts = new int[widths.length];
        final boolean centered = alignment == CENTER;
        final boolean atLeft = alignment == LEFT;
        disclosureSlot = centered ? (widths.length + 1) / 2 : atLeft ? 0 : widths.length;
        int left = 0;
        int right = 0;
        for (int i = 0; i < widths.length; i++) {
            if (i < disclosureSlot) left += widths[i];
            else right += widths[i];
        }
        final int side = Math.max(left, right);
        final int total = BUTTON_UNITS + (centered ? 2 * side : left + right);
        cellWidth = Math.min(desiredCell, available * BUTTON_UNITS / total);
        origin = centered ? (available - pixels(total)) / 2 : atLeft ? 0 : available - pixels(total);
        disclosureUnits = centered ? side : left;

        int start = centered ? side - left : 0;
        for (int i = 0; i < widths.length; i++) {
            if (i == disclosureSlot) start += BUTTON_UNITS;
            toolStarts[i] = start;
            start += widths[i];
        }
    }

    private int pixels(int units) { return units * cellWidth / BUTTON_UNITS; }
    int toolLeft(int index) { return origin + pixels(toolStarts[index]); }
    int toolWidth(int index) {
        return pixels(toolStarts[index] + toolUnits[index]) - pixels(toolStarts[index]);
    }
    int disclosureLeft() { return origin + pixels(disclosureUnits); }

    // Kept for fixed-width callers and their geometry checks.
    int toolSlot(int index) {
        return index < disclosureSlot ? index : index + 1;
    }
    int left(int slot) { return origin + slot * cellWidth; }
}
