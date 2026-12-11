// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui;

final class StablePopupHit {
    private StablePopupHit() {}

    static int nearCell(float offset, float cell, int count) {
        return Math.max(0, Math.min(count - 1, (int) Math.floor(offset / cell)));
    }

    static int nearest(float finger, float[] centers, int previous, float slop) {
        if (centers.length == 0) throw new IllegalArgumentException("empty popup row");
        int best = 0;
        float bestDistance = Math.abs(centers[0] - finger);
        for (int i = 1; i < centers.length; ++i) {
            float distance = Math.abs(centers[i] - finger);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        if (previous >= 0 && previous < centers.length &&
                Math.abs(centers[previous] - finger) <= bestDistance + 2 * slop) return previous;
        return best;
    }
}
