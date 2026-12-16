package com.vektor.hud;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

public class MainActivity extends Activity implements Sampler.Listener {
    private Sampler s;
    private SharedPreferences p;
    private Widgets.Gauge gCpu, gGpu, gRam;
    private Widgets.Graph graph;
    private Widgets.Engage engage;
    private Widgets.Segmented style;
    private TextView sRam, sCpu, sTemp;
    private boolean pendingStart;
    private int d;
    private final SharedPreferences.OnSharedPreferenceChangeListener styleSync = (sp, k) -> {
        if (Prefs.STYLE.equals(k) && style != null) style.select(sp.getInt(Prefs.STYLE, 0));
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        s = Sampler.get(this);
        p = Prefs.get(this);
        Ui.theme(p.getInt(Prefs.THEME, 0));
        s.setRate(Prefs.rateMs(p));
        d = (int) Ui.dp(this, 1);
        setContentView(build());
        p.registerOnSharedPreferenceChangeListener(styleSync);
        if (getIntent().getBooleanExtra("engage", false)) engage();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (i.getBooleanExtra("engage", false) && !OverlayService.running) engage();
    }

    @Override protected void onResume() {
        super.onResume();
        s.add(this);
        if (pendingStart && Settings.canDrawOverlays(this)) {
            pendingStart = false;
            OverlayService.start(this);
            engage.setOn(true);
        } else engage.setOn(OverlayService.running);
    }

    @Override protected void onPause() {
        s.remove(this);
        super.onPause();
    }

    @Override protected void onDestroy() {
        p.unregisterOnSharedPreferenceChangeListener(styleSync);
        super.onDestroy();
    }

    @Override public void onSample() {
        engage.setOn(OverlayService.running);
        gCpu.set(s.cpu, s.cpuMhz > 0 ? s.cpuMhz + " MHz" : (s.cpuEstimated ? "EST." : ""));
        if (s.gpu >= 0) gGpu.set(s.gpu, s.gpuMhz > 0 ? s.gpuMhz + " MHz" : "");
        else gGpu.setText(s.gpuMhz > 0 ? String.valueOf(s.gpuMhz) : "N/A", s.gpuMhz > 0 ? "MHz" : "LOCKED");
        gRam.set(s.ram, Ui.gb(s.ramUsed) + " GB");
        sRam.setText(Ui.gb(s.ramUsed) + " / " + Ui.gb(s.ramTotal) + " GB");
        sCpu.setText(s.cpuMhz > 0 ? String.format(Locale.US, "%.2f GHz", s.cpuMhz / 1000f) : s.cores + " cores");
        sTemp.setText(s.temp < 0 ? "--" : String.format(Locale.US, "%.1f °C", s.temp));
        graph.invalidate();
    }

    // ------------------------------------------------------------------ actions
    private void engage() {
        if (OverlayService.running) {
            OverlayService.stop(this);
            engage.setOn(false);
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        if (!Settings.canDrawOverlays(this)) {
            pendingStart = true;
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            return;
        }
        OverlayService.start(this);
        engage.setOn(true);
    }

    // ------------------------------------------------------------------ layout
    private View build() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(18 * d, 14 * d, 18 * d, 28 * d);
        sv.addView(col);

        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            sv.setOnApplyWindowInsetsListener((v, in) -> {
                android.graphics.Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                col.setPadding(18 * d + i.left, 14 * d + i.top, 18 * d + i.right, 28 * d + i.bottom);
                return WindowInsets.CONSUMED;
            });
        }

        // header
        LinearLayout head = row();
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(0, 6 * d, 0, 0);
        head.addView(new Widgets.Logo(this), new LinearLayout.LayoutParams(48 * d, 48 * d));
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        brand.setPadding(12 * d, 0, 0, 0);
        brand.addView(tv("VEKTOR", 26, Ui.TEXT, Ui.HEAD, 0.32f));
        TextView tag = tv("SYSTEM TELEMETRY HUD", 9.5f, Ui.DIM, Ui.MONO, 0.28f);
        tag.setPadding(0, 4 * d, 0, 0);
        brand.addView(tag);
        head.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        TextView live = tv("● LIVE", 10, Ui.RAM, Ui.MONO, 0.2f);
        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(99 * d);
        pill.setColor(Ui.a(Ui.RAM, 0x14));
        pill.setStroke(d, Ui.a(Ui.RAM, 0x50));
        live.setBackground(pill);
        live.setPadding(10 * d, 6 * d, 10 * d, 6 * d);
        live.animate().alpha(0.55f).setDuration(900).withEndAction(new Runnable() {
            boolean dim = true;
            @Override public void run() {
                dim = !dim;
                live.animate().alpha(dim ? 0.55f : 1f).setDuration(900).withEndAction(this).start();
            }
        }).start();
        head.addView(live);
        col.addView(head);

        // telemetry
        LinearLayout tele = card(col, "TELEMETRY", 20);
        LinearLayout gauges = row();
        gCpu = new Widgets.Gauge(this, "CPU", Ui.CPU);
        gGpu = new Widgets.Gauge(this, "GPU", Ui.GPU);
        gRam = new Widgets.Gauge(this, "RAM", Ui.RAM);
        for (View g : new View[]{gCpu, gGpu, gRam}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(2 * d, 0, 2 * d, 0);
            gauges.addView(g, lp);
        }
        tele.addView(gauges);
        graph = new Widgets.Graph(this, s);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, 150 * d);
        glp.topMargin = 16 * d;
        tele.addView(graph, glp);
        LinearLayout stats = row();
        stats.setPadding(0, 18 * d, 0, 0);
        sRam = stat(stats, "MEMORY");
        sCpu = stat(stats, "PEAK CLOCK");
        sTemp = stat(stats, "BATTERY");
        tele.addView(stats);

        // engage
        engage = new Widgets.Engage(this);
        engage.setOnClickListener(v -> engage());
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, 74 * d);
        elp.topMargin = 18 * d;
        col.addView(engage, elp);

        // overlay settings
        LinearLayout ov = card(col, "OVERLAY", 18);
        label(ov, "LAYOUT", "or tap the overlay");
        style = new Widgets.Segmented(this, Ui.CPU, "BAR", "PANEL", "MICRO", "SIDE");
        style.set(p.getInt(Prefs.STYLE, 0), i -> p.edit().putInt(Prefs.STYLE, i).apply());
        ov.addView(style);

        label(ov, "THEME", null);
        Widgets.Segmented th = new Widgets.Segmented(this, Ui.CPU, Ui.THEMES);
        th.set(p.getInt(Prefs.THEME, 0), i -> { p.edit().putInt(Prefs.THEME, i).commit(); Ui.theme(i); recreate(); });
        ov.addView(th);

        label(ov, "LABELS", null);
        Widgets.Segmented ic = new Widgets.Segmented(this, Ui.GPU, "TEXT", "ICONS");
        ic.set(p.getInt(Prefs.ICONS, 0), i -> p.edit().putInt(Prefs.ICONS, i).apply());
        ov.addView(ic);

        label(ov, "NOTIFICATIONS", "banners over any app");
        Widgets.Segmented nt = new Widgets.Segmented(this, Ui.RAM, "OFF", "APP ONLY", "FULL");
        nt.set(p.getInt(Prefs.NOTIF, 0), i -> {
            p.edit().putInt(Prefs.NOTIF, i).apply();
            if (i > 0 && !notifAccess()) {
                android.widget.Toast.makeText(this, "Turn on VEKTOR in Notification access", android.widget.Toast.LENGTH_LONG).show();
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            }
        });
        ov.addView(nt);

        label(ov, "METRICS", null);
        LinearLayout chips = row();
        addChip(chips, "CPU", Ui.CPU, Prefs.CPU, true);
        addChip(chips, "GPU", Ui.GPU, Prefs.GPU, true);
        addChip(chips, "RAM", Ui.RAM, Prefs.RAM, true);
        addChip(chips, "TEMP", Ui.TMP, Prefs.TMP, false);
        ov.addView(chips);

        label(ov, "SIZE", null);
        Widgets.Segmented size = new Widgets.Segmented(this, Ui.GPU, "COMPACT", "STANDARD", "LARGE");
        size.set(p.getInt(Prefs.SIZE, 1), i -> p.edit().putInt(Prefs.SIZE, i).apply());
        ov.addView(size);

        label(ov, "OPACITY", null);
        Widgets.Slider op = new Widgets.Slider(this, 35, 100);
        op.set(p.getInt(Prefs.ALPHA, 92), v -> p.edit().putInt(Prefs.ALPHA, v).apply());
        ov.addView(op);

        label(ov, "REFRESH", null);
        Widgets.Segmented rate = new Widgets.Segmented(this, Ui.RAM, "0.5 s", "1 s", "2 s");
        rate.set(p.getInt(Prefs.RATE, 1), i -> { p.edit().putInt(Prefs.RATE, i).apply(); s.setRate(Prefs.RATES[i]); });
        ov.addView(rate);

        label(ov, "TOUCH", "click-through caps opacity at 80%");
        Widgets.Segmented lock = new Widgets.Segmented(this, Ui.TMP, "DRAGGABLE", "CLICK-THROUGH");
        lock.set(p.getBoolean(Prefs.LOCK, false) ? 1 : 0, i -> p.edit().putBoolean(Prefs.LOCK, i == 1).apply());
        ov.addView(lock);

        TextView reset = tv("RESET POSITION", 10.5f, Ui.CPU, Ui.MONO, 0.2f);
        reset.setGravity(Gravity.CENTER);
        reset.setPadding(0, 18 * d, 0, 4 * d);
        reset.setOnClickListener(v -> {
            p.edit().remove(Prefs.X).remove(Prefs.Y).apply();
            if (OverlayService.running) { OverlayService.stop(this); OverlayService.start(this); }
        });
        ov.addView(reset);

        // device
        LinearLayout dev = card(col, "DEVICE", 18);
        kv(dev, "Model", Build.MANUFACTURER.toUpperCase(Locale.US) + " " + Build.MODEL);
        kv(dev, "Chipset", Build.VERSION.SDK_INT >= 31 && !Build.UNKNOWN.equals(Build.SOC_MODEL) ? Build.SOC_MODEL : Build.HARDWARE);
        kv(dev, "Android", Build.VERSION.RELEASE + "  ·  API " + Build.VERSION.SDK_INT);
        kv(dev, "CPU", s.cores + " cores" + (s.cpuMaxMhz > 0 ? String.format(Locale.US, "  ·  %.2f GHz max", s.cpuMaxMhz / 1000f) : ""));
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(mi);
        kv(dev, "Memory", Ui.gb(mi.totalMem) + " GB");
        kv(dev, "GPU sensor", s.gpuSource);
        TextView note = tv("Android 8+ hides system-wide CPU counters from apps, so CPU load is modelled from live core clocks. "
                + "GPU load is read straight from the driver wherever the chip vendor exposes it.", 11, Ui.DIM, Ui.BODY, 0f);
        note.setLineSpacing(3 * d, 1f);
        note.setPadding(0, 14 * d, 0, 0);
        dev.addView(note);

        // quick start
        LinearLayout tips = card(col, "QUICK START", 18);
        tip(tips, "01", "Tap ENGAGE HUD and allow “Display over other apps”.");
        tip(tips, "02", "Drag the overlay anywhere. Tap it to switch layout.");
        tip(tips, "03", "Add the VEKTOR HUD tile to Quick Settings for one-tap toggling.");

        TextView foot = tv("VEKTOR v1.0  ·  NO ADS  ·  NO TRACKING  ·  OFFLINE", 9, 0xFF3A4256, Ui.MONO, 0.18f);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, 26 * d, 0, 0);
        col.addView(foot);
        return sv;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    private TextView tv(String t, float sp, int color, Typeface tf, float spacing) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setTypeface(tf);
        v.setLetterSpacing(spacing);
        v.setIncludeFontPadding(false);
        return v;
    }

    private LinearLayout card(LinearLayout parent, String title, int top) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.card(this));
        c.setPadding(16 * d, 16 * d, 16 * d, 18 * d);
        LinearLayout h = row();
        h.setGravity(Gravity.CENTER_VERTICAL);
        View bar = new View(this);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Ui.CPU, Ui.GPU});
        g.setCornerRadius(2 * d);
        bar.setBackground(g);
        h.addView(bar, new LinearLayout.LayoutParams(3 * d, 12 * d));
        TextView t = tv(title, 10.5f, Ui.TEXT, Ui.MONO, 0.3f);
        t.setPadding(9 * d, 0, 0, 0);
        h.addView(t);
        h.setPadding(0, 0, 0, 14 * d);
        c.addView(h);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = top * d;
        parent.addView(c, lp);
        return c;
    }

    private boolean notifAccess() {
        String v = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return v != null && v.contains(getPackageName());
    }

    private void label(LinearLayout parent, String t, String hint) {
        LinearLayout r = row();
        r.setPadding(2 * d, parent.getChildCount() > 1 ? 18 * d : 0, 2 * d, 8 * d);
        r.addView(tv(t, 9.5f, Ui.DIM, Ui.MONO, 0.25f), new LinearLayout.LayoutParams(0, -2, 1));
        if (hint != null) r.addView(tv(hint, 10, 0xFF4A5368, Ui.BODY, 0f));
        parent.addView(r);
    }

    private TextView stat(LinearLayout parent, String t) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.addView(tv(t, 8.5f, Ui.DIM, Ui.MONO, 0.25f));
        TextView v = tv("--", 13, Ui.TEXT, Ui.MONO, 0f);
        v.setPadding(0, 7 * d, 0, 0);
        c.addView(v);
        parent.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
        return v;
    }

    private void addChip(LinearLayout parent, String label, int color, String key, boolean def) {
        Widgets.Chip c = new Widgets.Chip(this, label, color);
        c.set(p.getBoolean(key, def), () -> p.edit().putBoolean(key, c.on).apply());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(parent.getChildCount() == 0 ? 0 : 5 * d, 0, 0, 0);
        parent.addView(c, lp);
    }

    private void kv(LinearLayout parent, String k, String v) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, 9 * d, 0, 9 * d);
        r.addView(tv(k.toUpperCase(Locale.US), 9.5f, Ui.DIM, Ui.MONO, 0.2f), new LinearLayout.LayoutParams(0, -2, 1));
        TextView val = tv(v, 12.5f, Ui.TEXT, Ui.BODY, 0f);
        val.setGravity(Gravity.END);
        r.addView(val, new LinearLayout.LayoutParams(0, -2, 1.6f));
        parent.addView(r);
        View sep = new View(this);
        sep.setBackgroundColor(Ui.LINE);
        parent.addView(sep, new LinearLayout.LayoutParams(-1, Math.max(1, d / 2)));
    }

    private void tip(LinearLayout parent, String n, String t) {
        LinearLayout r = row();
        r.setPadding(0, 7 * d, 0, 7 * d);
        r.addView(tv(n, 11, Ui.CPU, Ui.MONO, 0.1f), new LinearLayout.LayoutParams(30 * d, -2));
        TextView tx = tv(t, 13, 0xFFB9C3D6, Ui.BODY, 0f);
        tx.setLineSpacing(2 * d, 1f);
        r.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
        parent.addView(r);
    }
}
