package com.candybar.launcher;

/** Small colour helpers for the themes. */
final class Colors {
    private Colors() { }

    /** a → b by t (0..1), opaque. */
    static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    static int alpha(int color, int alpha) { return (color & 0x00FFFFFF) | alpha << 24; }

    static float luma(int c) { return (0.299f * ((c >> 16) & 0xFF) + 0.587f * ((c >> 8) & 0xFF) + 0.114f * (c & 0xFF)) / 255f; }

    /** Black or white, whichever reads better on the colour. */
    static int on(int bg) { return luma(bg) > 0.55f ? 0xFF111111 : 0xFFFFFFFF; }
}
