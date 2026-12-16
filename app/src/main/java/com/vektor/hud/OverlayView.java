package com.vektor.hud;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The floating HUD. Three layouts: BAR, PANEL, MICRO. Everything is drawn by hand. */
@SuppressLint("ViewConstructor")
public class OverlayView extends View {
    static final int BAR = 0, PANEL = 1, MICRO = 2, SIDE = 3;
    static final float[] SCALES = {0.85f, 1f, 1.22f};

    private final SharedPreferences p;
    private final Sampler s;
    private int style;
    boolean mini, icons;
    private float u; // 1 "design dp" at current scale
    private boolean mC, mG, mR, mT;

    private final Paint bg = Ui.paint(0xF0080A10), stroke = Ui.paint(0), fill = Ui.paint(0), line = Ui.paint(0);
    private final Paint lbl = Ui.text(0, Ui.HEAD, 10), val = Ui.text(Ui.TEXT, Ui.MONO, 12), unit = Ui.text(Ui.DIM, Ui.MONO, 8);
    private final RectF r = new RectF();
    private final Path path = new Path();

    private static final class M {
        String label, value, unit; float pct; int color; float[] hist;
    }

    public OverlayView(Context c, SharedPreferences prefs) {
        super(c);
        p = prefs;
        s = Sampler.get(c);
        stroke.setStyle(Paint.Style.STROKE);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        lbl.setLetterSpacing(0.12f);
        applyPrefs();
    }

    void applyPrefs() {
        style = p.getInt(Prefs.STYLE, BAR);
        mini = p.getBoolean(Prefs.MINI, false);
        icons = p.getInt(Prefs.ICONS, 0) == 1;
        Ui.theme(p.getInt(Prefs.THEME, 0));
        u = SCALES[Math.max(0, Math.min(2, p.getInt(Prefs.SIZE, 1)))] * getResources().getDisplayMetrics().density;
        mC = p.getBoolean(Prefs.CPU, true);
        mG = p.getBoolean(Prefs.GPU, true);
        mR = p.getBoolean(Prefs.RAM, true);
        mT = p.getBoolean(Prefs.TMP, false);
        setAlpha(p.getInt(Prefs.ALPHA, 92) / 100f);
        stroke.setStrokeWidth(Math.max(1f, u * 0.8f));
        requestLayout();
        invalidate();
    }

    private List<M> metrics() {
        List<M> l = new ArrayList<>(4);
        if (mC) l.add(m("CPU", pct(s.cpu), "%", s.cpu, Ui.CPU, s.hCpu));
        if (mG) {
            if (s.gpu >= 0) l.add(m("GPU", pct(s.gpu), "%", s.gpu, Ui.GPU, s.hGpu));
            else l.add(m("GPU", s.gpuMhz > 0 ? String.valueOf(s.gpuMhz) : "N/A", s.gpuMhz > 0 ? "MHz" : "", -1, Ui.GPU, null));
        }
        if (mR) l.add(m("RAM", pct(s.ram), "%", s.ram, Ui.RAM, s.hRam));
        if (mT) l.add(m("TEMP", s.temp < 0 ? "--" : String.format(Locale.US, "%.0f", s.temp), "°C",
                s.temp < 0 ? -1 : Math.min(100, s.temp / 50f * 100f), Ui.TMP, null));
        return l;
    }

    private static String pct(float v) { return String.valueOf(Math.round(v)); }

    private static M m(String label, String value, String unit, float pct, int color, float[] h) {
        M m = new M();
        m.label = label; m.value = value; m.unit = unit; m.pct = pct; m.color = color; m.hist = h;
        return m;
    }

    private int count() { return (mC ? 1 : 0) + (mG ? 1 : 0) + (mR ? 1 : 0) + (mT ? 1 : 0); }

    @Override protected void onMeasure(int w, int h) {
        int n = Math.max(1, count());
        float W, H;
        if (mini) { W = H = 34 * u; }
        else switch (style) {
            case PANEL: W = 148 * u; H = 30 * u + n * 38 * u + 4 * u; break;
            case SIDE: W = 40 * u; H = 26 * u + n * 64 * u; break;
            case MICRO: W = 58 * u; H = 10 * u + n * 15 * u; break;
            default: W = 14 * u + n * 66 * u; H = 30 * u;
        }
        baseW = W; baseH = H;
        if (nTitle != null) { W = Math.max(W, 200 * u); H += 42 * u; }
        setMeasuredDimension((int) Math.ceil(W), (int) Math.ceil(H));
    }

    // ---------- notification attached to the HUD ----------
    private float baseW, baseH;
    private String nApp, nTitle, nText;
    private android.graphics.drawable.Drawable nIcon;
    private android.app.PendingIntent nPi;
    private long nBorn;
    private static final long NLIFE = 5000;
    private final Runnable nClear = this::clearNotif;

    void notify(String app, android.graphics.drawable.Drawable icon, String title, String text, android.app.PendingIntent pi) {
        nApp = app; nIcon = icon; nTitle = title; nText = text; nPi = pi; nBorn = SystemClock.uptimeMillis();
        removeCallbacks(nClear);
        postDelayed(nClear, NLIFE);
        requestLayout(); invalidate();
    }

    boolean hasNotif() { return nTitle != null; }

    void openNotif() {
        android.app.PendingIntent pi = nPi;
        clearNotif();
        if (pi == null) return;
        try {
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                android.app.ActivityOptions o = android.app.ActivityOptions.makeBasic();
                o.setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                pi.send(getContext(), 0, null, null, null, null, o.toBundle());
            } else pi.send();
        } catch (Exception ignored) {}
    }

    private void clearNotif() {
        removeCallbacks(nClear);
        nTitle = null; nIcon = null; nPi = null;
        requestLayout(); invalidate();
    }

    private void drawNotif(Canvas c, float w, float y0) {
        float h = 38 * u, rad = 10 * u;
        r.set(0, y0, w, y0 + h);
        c.drawRoundRect(r, rad, rad, bg);
        r.inset(stroke.getStrokeWidth() / 2, stroke.getStrokeWidth() / 2);
        stroke.setShader(new LinearGradient(0, y0, w, y0 + h, Ui.a(Ui.CPU, 0xB0), Ui.a(Ui.GPU, 0xB0), Shader.TileMode.CLAMP));
        c.drawRoundRect(r, rad, rad, stroke);
        stroke.setShader(null);
        float is = 24 * u, ix = 7 * u, iy = y0 + (h - is) / 2;
        fill.setColor(Ui.CARD2);
        c.drawCircle(ix + is / 2, iy + is / 2, is / 2, fill);
        if (nIcon != null) {
            int pd = (int) (3 * u);
            nIcon.setBounds((int) ix + pd, (int) iy + pd, (int) (ix + is) - pd, (int) (iy + is) - pd);
            nIcon.draw(c);
        }
        float tx = ix + is + 7 * u, avail = w - tx - 8 * u;
        android.text.TextPaint tp = new android.text.TextPaint(lbl);
        tp.setTextSize(7.5f * u); tp.setColor(Ui.CPU);
        boolean two = nText != null && !nText.isEmpty();
        float top = two ? y0 + 12 * u : y0 + 16 * u;
        c.drawText(android.text.TextUtils.ellipsize(nApp.toUpperCase(Locale.US), tp, avail, android.text.TextUtils.TruncateAt.END).toString(), tx, top, tp);
        tp.set(val); tp.setTextSize(10 * u); tp.setColor(Ui.TEXT);
        c.drawText(android.text.TextUtils.ellipsize(nTitle, tp, avail, android.text.TextUtils.TruncateAt.END).toString(), tx, top + 11 * u, tp);
        if (two) {
            tp.set(unit); tp.setTextSize(8.5f * u); tp.setColor(Ui.DIM);
            c.drawText(android.text.TextUtils.ellipsize(nText.replace('\n', ' '), tp, avail, android.text.TextUtils.TruncateAt.END).toString(), tx, top + 22 * u, tp);
        }
        float k = Math.max(0f, 1f - (SystemClock.uptimeMillis() - nBorn) / (float) NLIFE);
        fill.setColor(Ui.CPU);
        c.drawRect(rad, y0 + h - 2 * u, rad + (w - 2 * rad) * k, y0 + h - 1 * u, fill);
        postInvalidateDelayed(50);
    }

    @Override protected void onDraw(Canvas c) {
        List<M> ms = metrics();
        float w = getWidth(), h = getHeight();
        if (nTitle != null) {
            drawNotif(c, w, baseH + 4 * u);
            w = baseW; h = baseH;
        }
        if (mini) { drawDot(c, w); return; }
        if (style == PANEL) drawPanel(c, ms, w, h);
        else if (style == SIDE) drawSide(c, ms, w, h);
        else if (style == MICRO) drawMicro(c, ms, w, h);
        else drawBar(c, ms, w, h);
    }

    private void frame(Canvas c, float w, float h, float rad) {
        r.set(0, 0, w, h);
        c.drawRoundRect(r, rad, rad, bg);
        r.inset(stroke.getStrokeWidth() / 2, stroke.getStrokeWidth() / 2);
        stroke.setShader(new LinearGradient(0, 0, w, h, Ui.a(Ui.CPU, 0xB0), Ui.a(Ui.GPU, 0xB0), Shader.TileMode.CLAMP));
        c.drawRoundRect(r, rad, rad, stroke);
        stroke.setShader(null);
    }

    private void drawBar(Canvas c, List<M> ms, float w, float h) {
        frame(c, w, h, h / 2);
        float x = 7 * u, seg = 66 * u;
        for (int i = 0; i < ms.size(); i++) {
            M m = ms.get(i);
            float sx = x + i * seg;
            if (i > 0) {
                fill.setColor(Ui.LINE);
                c.drawRect(sx, 8 * u, sx + Math.max(1, u * 0.7f), h - 8 * u, fill);
            }
            float tx = sx + 8 * u, base = h / 2 + 3.4f * u - 2 * u;
            float lw = label(c, m, tx, base, 8.5f * u);
            val.setTextSize(12.5f * u);
            val.setColor(m.pct >= 90 ? Ui.HOT : Ui.TEXT);
            c.drawText(m.value, tx + lw + 5 * u, base + 0.6f * u, val);
            float vw = val.measureText(m.value);
            unit.setTextSize(7.5f * u);
            c.drawText(m.unit, tx + lw + 5 * u + vw + 1.5f * u, base, unit);
            // progress
            float by = h - 8.5f * u, bx0 = tx, bx1 = sx + seg - 8 * u;
            fill.setColor(Ui.FAINT);
            r.set(bx0, by, bx1, by + 1.8f * u);
            c.drawRoundRect(r, u, u, fill);
            if (m.pct >= 0) {
                fill.setColor(Ui.heat(m.color, m.pct));
                r.right = bx0 + (bx1 - bx0) * m.pct / 100f;
                c.drawRoundRect(r, u, u, fill);
            }
        }
    }

    private void drawPanel(Canvas c, List<M> ms, float w, float h) {
        frame(c, w, h, 12 * u);
        float pad = 10 * u;
        // header
        lbl.setTextSize(8.5f * u);
        lbl.setColor(Ui.TEXT);
        lbl.setLetterSpacing(0.32f);
        c.drawText("VEKTOR", pad + 12 * u, 18 * u, lbl);
        lbl.setLetterSpacing(0.12f);
        drawMark(c, pad + 4.5f * u, 15 * u, 4.6f * u);
        boolean blink = (SystemClock.uptimeMillis() / 600) % 2 == 0;
        fill.setColor(blink ? Ui.RAM : Ui.a(Ui.RAM, 0x50));
        c.drawCircle(w - pad - 2 * u, 15 * u, 2.2f * u, fill);
        unit.setTextSize(7 * u);
        String live = "LIVE";
        c.drawText(live, w - pad - 7 * u - unit.measureText(live), 17.5f * u, unit);
        fill.setColor(Ui.LINE);
        c.drawRect(pad, 25 * u, w - pad, 25 * u + Math.max(1, 0.7f * u), fill);

        float y = 30 * u;
        for (M m : ms) {
            label(c, m, pad, y + 11 * u, 8.5f * u);
            val.setTextSize(13f * u);
            val.setColor(m.pct >= 90 ? Ui.HOT : Ui.TEXT);
            unit.setTextSize(7.5f * u);
            float uw = unit.measureText(m.unit);
            c.drawText(m.unit, w - pad - uw, y + 11.5f * u, unit);
            float vw = val.measureText(m.value);
            c.drawText(m.value, w - pad - uw - 2 * u - vw, y + 12 * u, val);
            float gy0 = y + 16 * u, gy1 = y + 32 * u;
            if (m.hist != null) spark(c, m.hist, pad, gy0, w - pad, gy1, m.color);
            else if (m.pct >= 0) {
                fill.setColor(Ui.FAINT);
                r.set(pad, gy1 - 3 * u, w - pad, gy1 - 1 * u);
                c.drawRoundRect(r, u, u, fill);
                fill.setColor(m.color);
                r.right = pad + (w - 2 * pad) * m.pct / 100f;
                c.drawRoundRect(r, u, u, fill);
            } else {
                unit.setTextSize(7 * u);
                c.drawText("counters locked", pad, gy1 - 3 * u, unit);
            }
            y += 38 * u;
        }
        if (ms.size() > 0) postInvalidateDelayed(600);
    }

    private void spark(Canvas c, float[] hist, float x0, float y0, float x1, float y1, int color) {
        int n = Math.min(Math.max(s.count, 2), 40);
        float step = (x1 - x0) / (n - 1);
        path.reset();
        for (int i = 0; i < n; i++) {
            float v = hist[hist.length - n + i];
            float x = x0 + i * step, y = y1 - (y1 - y0) * v / 100f;
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        Path f = new Path(path);
        f.lineTo(x1, y1);
        f.lineTo(x0, y1);
        f.close();
        fill.setShader(new LinearGradient(0, y0, 0, y1, Ui.a(color, 0x55), Ui.a(color, 0x00), Shader.TileMode.CLAMP));
        c.drawPath(f, fill);
        fill.setShader(null);
        line.setColor(color);
        line.setStrokeWidth(1.3f * u);
        c.drawPath(path, line);
        fill.setColor(Ui.FAINT);
        c.drawRect(x0, y1, x1, y1 + Math.max(1, 0.6f * u), fill);
    }

    private void drawMicro(Canvas c, List<M> ms, float w, float h) {
        frame(c, w, h, 7 * u);
        float y = 5 * u;
        for (M m : ms) {
            if (icons) glyph(c, m.label, 6 * u, y + 7.5f * u, 9 * u, m.color);
            else { lbl.setTextSize(8 * u); lbl.setColor(m.color); c.drawText(m.label.substring(0, 1), 7 * u, y + 11 * u, lbl); }
            val.setTextSize(11 * u);
            val.setColor(m.pct >= 90 ? Ui.HOT : Ui.TEXT);
            String v = m.value + ("%".equals(m.unit) ? "%" : "°C".equals(m.unit) ? "°" : "");
            c.drawText(v, w - 7 * u - val.measureText(v), y + 11.5f * u, val);
            y += 15 * u;
        }
    }

    /** Tiny hexagon + V brand mark. */
    private void drawMark(Canvas c, float cx, float cy, float rad) {
        path.reset();
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(-90 + i * 60);
            float x = cx + (float) Math.cos(a) * rad, y = cy + (float) Math.sin(a) * rad;
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        path.close();
        line.setStrokeWidth(0.9f * u);
        line.setColor(Ui.CPU);
        c.drawPath(path, line);
        path.reset();
        path.moveTo(cx - rad * 0.45f, cy - rad * 0.38f);
        path.lineTo(cx, cy + rad * 0.45f);
        path.lineTo(cx + rad * 0.45f, cy - rad * 0.38f);
        line.setColor(Ui.TEXT);
        line.setStrokeWidth(1.2f * u);
        c.drawPath(path, line);
    }

    // minimized: glowing orb, ring = CPU load, center = hottest value
    private void drawDot(Canvas c, float w) {
        float cx = w / 2f, rad = w / 2f - 3 * u;
        float load = Math.max(s.cpu, Math.max(s.gpu, 0));
        int col = load >= 90 ? Ui.HOT : Ui.CPU;
        fill.setShader(null);
        fill.setColor(Ui.a(col, 46));
        c.drawCircle(cx, cx, rad + 2.5f * u, fill);
        c.drawCircle(cx, cx, rad, bg);
        line.setShader(null);
        line.setStrokeWidth(2.4f * u);
        line.setColor(Ui.a(Ui.TEXT, 26));
        r.set(cx - rad + 1.5f * u, cx - rad + 1.5f * u, cx + rad - 1.5f * u, cx + rad - 1.5f * u);
        c.drawArc(r, 0, 360, false, line);
        line.setColor(col);
        c.drawArc(r, -90, 360f * Math.max(0.02f, Math.min(1f, s.cpu / 100f)), false, line);
        if (s.ram > 0) {
            line.setStrokeWidth(1.4f * u);
            line.setColor(Ui.a(Ui.RAM, 217));
            float i = 4.2f * u;
            r.inset(i, i);
            c.drawArc(r, -90, 360f * Math.min(1f, s.ram / 100f), false, line);
        }
        val.setTextSize(9.5f * u);
        val.setTextAlign(Paint.Align.CENTER);
        val.setColor(load >= 90 ? Ui.HOT : Ui.TEXT);
        c.drawText(pct(s.cpu), cx, cx - (val.descent() + val.ascent()) / 2f, val);
        val.setTextAlign(Paint.Align.LEFT);
        val.setColor(Ui.TEXT);
        val.setTextSize(12 * u);
    }

    private float label(Canvas c, M m, float x, float base, float size) {
        if (icons) { float g = size * 1.3f; glyph(c, m.label, x, base - size * 0.36f, g, m.color); return g; }
        lbl.setTextSize(size); lbl.setColor(m.color);
        c.drawText(m.label, x, base, lbl);
        return lbl.measureText(m.label);
    }

    // tiny vector glyphs: chip, graphics card, memory stick, thermometer
    private void glyph(Canvas c, String k, float x, float cy, float g, int col) {
        line.setShader(null); line.setColor(col); line.setStrokeWidth(Math.max(1f, g * 0.11f));
        fill.setShader(null); fill.setColor(col);
        float h = g / 2, cx = x + h;
        switch (k) {
            case "CPU":
                r.set(cx - h * .6f, cy - h * .6f, cx + h * .6f, cy + h * .6f);
                c.drawRoundRect(r, g * .1f, g * .1f, line);
                r.inset(h * .3f, h * .3f); c.drawRect(r, fill);
                for (int i = -1; i <= 1; i += 2) {
                    float o = i * h * .26f;
                    c.drawLine(cx + o, cy - h, cx + o, cy - h * .6f, line);
                    c.drawLine(cx + o, cy + h * .6f, cx + o, cy + h, line);
                    c.drawLine(cx - h, cy + o, cx - h * .6f, cy + o, line);
                    c.drawLine(cx + h * .6f, cy + o, cx + h, cy + o, line);
                }
                break;
            case "GPU":
                r.set(x, cy - h * .58f, x + g, cy + h * .58f);
                c.drawRoundRect(r, g * .1f, g * .1f, line);
                c.drawCircle(cx + h * .28f, cy, h * .3f, line);
                c.drawLine(x + h * .32f, cy - h * .22f, x + h * .32f, cy + h * .22f, line);
                break;
            case "RAM":
                r.set(x, cy - h * .45f, x + g, cy + h * .3f);
                c.drawRoundRect(r, g * .06f, g * .06f, line);
                for (int i = 1; i < 4; i++) { float lx = x + g * i / 4f; c.drawLine(lx, cy + h * .3f, lx, cy + h * .68f, line); }
                break;
            default:
                c.drawLine(cx, cy - h, cx, cy + h * .2f, line);
                c.drawCircle(cx, cy + h * .55f, h * .38f, fill);
        }
    }

    // sidebar: slim vertical strip docked to the edge
    private void drawSide(Canvas c, List<M> ms, float w, float h) {
        frame(c, w, h, 12 * u);
        drawMark(c, w / 2, 13 * u, 4.6f * u);
        float y = 24 * u, cx = w / 2;
        for (M m : ms) {
            if (icons) glyph(c, m.label, cx - 5.5f * u, y + 6 * u, 11 * u, m.color);
            else {
                lbl.setTextSize(8 * u); lbl.setColor(m.color); lbl.setTextAlign(Paint.Align.CENTER);
                c.drawText(m.label, cx, y + 9 * u, lbl); lbl.setTextAlign(Paint.Align.LEFT);
            }
            float t0 = y + 16 * u, t1 = y + 45 * u, rr = 2.5f * u;
            fill.setColor(Ui.FAINT);
            r.set(cx - rr, t0, cx + rr, t1);
            c.drawRoundRect(r, rr, rr, fill);
            if (m.pct >= 0) {
                r.top = t1 - (t1 - t0) * Math.max(0.06f, Math.min(1f, m.pct / 100f));
                fill.setShader(new LinearGradient(0, t1, 0, r.top, Ui.a(m.color, 0x55), Ui.heat(m.color, m.pct), Shader.TileMode.CLAMP));
                c.drawRoundRect(r, rr, rr, fill);
                fill.setShader(null);
            }
            val.setTextSize(10.5f * u); val.setColor(m.pct >= 90 ? Ui.HOT : Ui.TEXT); val.setTextAlign(Paint.Align.CENTER);
            c.drawText(m.value.length() > 4 ? m.value.substring(0, 4) : m.value, cx, y + 57 * u, val);
            val.setTextAlign(Paint.Align.LEFT);
            y += 64 * u;
        }
    }
}
