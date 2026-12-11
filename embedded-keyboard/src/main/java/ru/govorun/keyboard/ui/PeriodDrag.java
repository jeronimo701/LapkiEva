// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui;

final class PeriodDrag {
    private PeriodDrag() {}
    static boolean opens(float dx, float dy, float density, float touchSlop, float width, float height) {
        float threshold = Math.max(Math.max(touchSlop, 10 * density), Math.min(width, height) * 0.19f);
        // No popup for downward slips past the navigation area.
        return threshold > 0 && Math.hypot(dx, dy) >= threshold &&
                dy <= Math.max(4 * density, Math.abs(dx) * 0.5f);
    }
}
