// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui;

/** Reserves symmetric space around a centered toggle so it never jumps when opened. */
final class LowerToolsGeometry {
    static final int LEFT = 0, CENTER = 1, RIGHT = 2;
    final int cellWidth;
    final int disclosureSlot;
    private final int origin;

    LowerToolsGeometry(int available, int desiredCell, int items, int alignment) {
        final boolean centered = alignment == CENTER;
        final int paired = ((items + 1) / 2) * 2;
        final int slots = 1 + (centered ? paired : items);
        cellWidth = Math.min(desiredCell, available / slots);
        if (centered) {
            origin = (available - slots * cellWidth) / 2;
            disclosureSlot = paired / 2;
        } else if (alignment == LEFT) {
            origin = 0;
            disclosureSlot = 0;
        } else {
            origin = available - slots * cellWidth;
            disclosureSlot = items;
        }
    }

    int toolSlot(int index) {
        return index < disclosureSlot ? index : index + 1;
    }

    int left(int slot) {
        return origin + slot * cellWidth;
    }
}
