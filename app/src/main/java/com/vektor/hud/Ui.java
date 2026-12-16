package com.vektor.hud;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;

final class Ui {
    static final int BG = 0xFF05060A, CARD = 0xFF0B0E15, CARD2 = 0xFF121622, LINE = 0x17FFFFFF,
            TEXT = 0xFFEAF2FF, DIM = 0xFF6E7891, FAINT = 0xFF222838,
            CPU = 0xFF00E5FF, GPU = 0xFFB070FF, RAM = 0xFFC6FF3D, TMP = 0xFFFFB13D, HOT = 0xFFFF3D5A;
    static final Typeface HEAD = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    static final Typeface MONO = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
    static final Typeface BODY = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    static float dp(Context c, float v) { return v * c.getResources().getDisplayMetrics().density; }
    static int a(int color, int alpha) { return (color & 0xFFFFFF) | (alpha << 24); }
    static int heat(int base, float pct) { return pct >= 90 ? HOT : base; }

    static Paint paint(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        return p;
    }

    static Paint text(int color, Typeface tf, float size) {
        Paint p = paint(color);
        p.setTypeface(tf);
        p.setTextSize(size);
        return p;
    }

    static GradientDrawable card(Context c) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF0E121C, CARD});
        g.setCornerRadius(dp(c, 22));
        g.setStroke(Math.max(1, (int) dp(c, 1)), LINE);
        return g;
    }

    static String gb(long bytes) { return String.format(java.util.Locale.US, "%.1f", bytes / 1073741824.0); }
}
