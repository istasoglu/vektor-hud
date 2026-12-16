package com.vektor.hud;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    static final String MINI = "mini", THEME = "theme", ICONS = "icons", NOTIF = "notif";
    static final String STYLE = "style", SIZE = "size", ALPHA = "alpha", RATE = "rate",
            CPU = "m_cpu", GPU = "m_gpu", RAM = "m_ram", TMP = "m_tmp", LOCK = "lock", X = "x", Y = "y";
    static final int[] RATES = {500, 1000, 2000};

    static SharedPreferences get(Context c) { return c.getSharedPreferences("vektor", Context.MODE_PRIVATE); }
    static int rateMs(SharedPreferences p) { return RATES[Math.max(0, Math.min(2, p.getInt(RATE, 1)))]; }
}
