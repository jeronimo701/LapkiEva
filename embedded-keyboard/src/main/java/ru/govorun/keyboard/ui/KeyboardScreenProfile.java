// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui;

/** Geometry-based fallback for devices that expose different keyboard viewport sizes when unfolded. */
public enum KeyboardScreenProfile {
    EXTERNAL_PORTRAIT("external_portrait"), EXTERNAL_LANDSCAPE("external_landscape"),
    WIDE_PORTRAIT("wide_portrait"), WIDE_LANDSCAPE("wide_landscape");

    public enum Preference {
        LAYOUT("layout"), HEIGHT("height"), WIDTH("width"),
        BOTTOM_COMPRESSION("bottom_compression"), MANUAL_BOTTOM("manual_bottom_dp"),
        FLOATING("floating"), FLOAT_X("floating_x"), FLOAT_Y("floating_y"),
        FLOAT_WIDTH("floating_width"), FLOAT_PITCH("floating_pitch");
        private final String key;
        Preference(String key) { this.key = key; }
    }

    private static final int WIDE_MIN_DP = 560;
    private static final String PREFIX = "lapki_screen_profile_";
    private final String id;

    KeyboardScreenProfile(String id) { this.id = id; }

    public static KeyboardScreenProfile fromMetrics(
            boolean landscape, int smallestScreenWidthDp, int screenWidthDp, int screenHeightDp) {
        // Long-edge width alone would mistakenly classify a rotated cover screen as unfolded.
        // Ignore missing dimensions. A window that reports both dimensions can narrow the
        // bucket further, but a landscape window cannot make a phone layout into a wide one.
        int reported = positiveOrMissing(smallestScreenWidthDp);
        int width = positiveOrMissing(screenWidthDp);
        int height = positiveOrMissing(screenHeightDp);
        int viewportShortSide = width > 0 && height > 0 ? Math.min(width, height) : 0;
        int shortSide = reported > 0 && viewportShortSide > 0
                ? Math.min(reported, viewportShortSide)
                : Math.max(reported, viewportShortSide);
        boolean wide = shortSide >= WIDE_MIN_DP;
        if (wide) return landscape ? WIDE_LANDSCAPE : WIDE_PORTRAIT;
        return landscape ? EXTERNAL_LANDSCAPE : EXTERNAL_PORTRAIT;
    }

    private static int positiveOrMissing(int value) {
        return value > 0 && value <= 10000 ? value : 0;
    }

    public String key(Preference preference) {
        return PREFIX + id + "_" + preference.key;
    }

    public static boolean ownsKey(String key) {
        if (key == null || !key.startsWith(PREFIX)) return false;
        for (KeyboardScreenProfile profile : values()) {
            for (Preference preference : Preference.values()) {
                if (profile.key(preference).equals(key)) return true;
            }
        }
        return false;
    }
}
