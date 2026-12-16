package com.vektor.hud;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/** Hand-drawn components for the VEKTOR dashboard. */
final class Widgets {
    private Widgets() { }

    interface IntListener { void on(int v); }

    // ------------------------------------------------------------------ logo
    static final class Logo extends View {
        private final Paint stroke = Ui.paint(0), glow = Ui.paint(0), v = Ui.paint(Ui.TEXT), dot = Ui.paint(Ui.CPU);
        private final Path hex = new Path(), chev = new Path();

        Logo(Context c) {
            super(c);
            for (Paint p : new Paint[]{stroke, glow, v}) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeJoin(Paint.Join.ROUND);
                p.setStrokeCap(Paint.Cap.ROUND);
            }
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            float cx = w / 2f, cy = h / 2f, r = Math.min(w, h) * 0.42f;
            hex.reset();
            for (int i = 0; i < 6; i++) {
                double a = Math.toRadians(-90 + i * 60);
                float x = cx + (float) Math.cos(a) * r, y = cy + (float) Math.sin(a) * r;
                if (i == 0) hex.moveTo(x, y); else hex.lineTo(x, y);
            }
            hex.close();
            chev.reset();
            chev.moveTo(cx - r * 0.46f, cy - r * 0.38f);
            chev.lineTo(cx, cy + r * 0.45f);
            chev.lineTo(cx + r * 0.46f, cy - r * 0.38f);
            LinearGradient g = new LinearGradient(0, 0, w, h, Ui.CPU, Ui.GPU, Shader.TileMode.CLAMP);
            stroke.setShader(g);
            glow.setShader(g);
            stroke.setStrokeWidth(r * 0.11f);
            glow.setStrokeWidth(r * 0.3f);
            v.setStrokeWidth(r * 0.2f);
        }

        @Override protected void onDraw(Canvas c) {
            float t = (SystemClock.uptimeMillis() % 2400) / 2400f;
            glow.setAlpha((int) (40 + 40 * Math.sin(t * Math.PI * 2)));
            c.drawPath(hex, glow);
            c.drawPath(hex, stroke);
            c.drawPath(chev, v);
            float r = Math.min(getWidth(), getHeight()) * 0.42f;
            c.drawCircle(getWidth() / 2f, getHeight() / 2f + r * 0.72f, r * 0.07f, dot);
            postInvalidateOnAnimation();
        }
    }

    // ------------------------------------------------------------------ ring gauge
    static final class Gauge extends View {
        private final int color;
        private final String label;
        private float target, shown;
        private String sub = "", big = null;
        private final Paint track = Ui.paint(Ui.FAINT), arc = Ui.paint(0), glow = Ui.paint(0), tick = Ui.paint(0);
        private final Paint num = Ui.text(Ui.TEXT, Ui.HEAD, 10), pct = Ui.text(Ui.DIM, Ui.MONO, 10),
                lbl = Ui.text(0, Ui.HEAD, 10), subP = Ui.text(Ui.DIM, Ui.MONO, 10);
        private final RectF box = new RectF();

        Gauge(Context c, String label, int color) {
            super(c);
            this.label = label;
            this.color = color;
            for (Paint p : new Paint[]{track, arc, glow}) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
            }
            tick.setStrokeCap(Paint.Cap.ROUND);
            lbl.setColor(color);
            lbl.setLetterSpacing(0.3f);
            lbl.setTextAlign(Paint.Align.CENTER);
            num.setTextAlign(Paint.Align.CENTER);
            subP.setTextAlign(Paint.Align.CENTER);
        }

        void set(float v, String sub) { target = Math.max(0, Math.min(100, v)); big = null; this.sub = sub; invalidate(); }

        void setText(String big, String sub) { this.big = big; target = 0; this.sub = sub; invalidate(); }

        @Override protected void onMeasure(int w, int h) {
            int s = MeasureSpec.getSize(w);
            setMeasuredDimension(s, (int) (s * 1.08f));
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            float s = w, st = s * 0.065f;
            float cx = w / 2f, cy = s / 2f;
            float pad = st * 2.2f;
            box.set(cx - s / 2 + pad, cy - s / 2 + pad, cx + s / 2 - pad, cy + s / 2 - pad);
            track.setStrokeWidth(st);
            arc.setStrokeWidth(st);
            glow.setStrokeWidth(st * 2.6f);
            SweepGradient sg = new SweepGradient(cx, cy, new int[]{Ui.a(color, 0x55), color, color}, new float[]{0f, 0.75f, 1f});
            Matrix m = new Matrix();
            m.setRotate(135, cx, cy);
            sg.setLocalMatrix(m);
            arc.setShader(sg);
            glow.setShader(sg);
            pct.setTextSize(s * 0.08f);
            lbl.setTextSize(s * 0.08f);
            subP.setTextSize(s * 0.068f);
            tick.setStrokeWidth(Math.max(1, s * 0.012f));
        }

        @Override protected void onDraw(Canvas c) {
            shown += (target - shown) * 0.16f;
            float cx = getWidth() / 2f, cy = box.centerY(), rr = box.width() / 2, st = arc.getStrokeWidth();
            for (int i = 0; i <= 36; i++) {
                float f = i / 36f;
                double a = Math.toRadians(135 + 270 * f);
                float r0 = rr + st * 1.1f, r1 = r0 + (i % 6 == 0 ? st * 0.85f : st * 0.4f);
                tick.setColor(f * 100 <= shown && big == null ? Ui.a(color, 0xC0) : Ui.a(0xFFFFFF, 0x1C));
                c.drawLine(cx + (float) Math.cos(a) * r0, cy + (float) Math.sin(a) * r0,
                        cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1, tick);
            }
            c.drawArc(box, 135, 270, false, track);
            if (big == null && shown > 0.3f) {
                float sw = 270 * shown / 100f;
                glow.setAlpha(46);
                c.drawArc(box, 135, sw, false, glow);
                glow.setAlpha(255);
                if (shown >= 90) { arc.setShader(null); arc.setColor(Ui.HOT); }
                c.drawArc(box, 135, sw, false, arc);
                if (shown >= 90) onSizeChanged(getWidth(), getHeight(), 0, 0);
            }
            String n = big != null ? big : String.valueOf(Math.round(shown));
            num.setColor(big == null && shown >= 90 ? Ui.HOT : Ui.TEXT);
            num.setTextSize(box.width() * (n.length() > 3 ? 0.22f : 0.3f));
            float nw = num.measureText(n);
            float base = cy + num.getTextSize() * 0.3f;
            float shift = big == null ? pct.getTextSize() * 0.35f : 0;
            c.drawText(n, cx - shift, base, num);
            if (big == null) c.drawText("%", cx - shift + nw / 2 + pct.getTextSize() * 0.15f, base - num.getTextSize() * 0.42f, pct);
            c.drawText(label, cx, base + lbl.getTextSize() * 2f, lbl);
            c.drawText(sub, cx, getHeight() - subP.getTextSize() * 0.4f, subP);
            if (Math.abs(target - shown) > 0.05f) postInvalidateOnAnimation();
        }
    }

    // ------------------------------------------------------------------ live graph
    static final class Graph extends View {
        private final Sampler s;
        private final Paint grid = Ui.paint(0x10FFFFFF), line = Ui.paint(0), fill = Ui.paint(0),
                legend = Ui.text(Ui.DIM, Ui.MONO, 10), axis = Ui.text(0xFF3A4256, Ui.MONO, 10);
        private final Path p = new Path(), f = new Path();

        Graph(Context c, Sampler s) {
            super(c);
            this.s = s;
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeJoin(Paint.Join.ROUND);
            line.setStrokeCap(Paint.Cap.ROUND);
            line.setStrokeWidth(Ui.dp(c, 1.8f));
            legend.setTextSize(Ui.dp(c, 9.5f));
            legend.setLetterSpacing(0.15f);
            axis.setTextSize(Ui.dp(c, 8));
            grid.setStrokeWidth(Math.max(1, Ui.dp(c, 0.7f)));
        }

        @Override protected void onDraw(Canvas c) {
            float d = Ui.dp(getContext(), 1);
            float top = 26 * d, bot = getHeight() - 4 * d, left = 0, right = getWidth() - 26 * d;
            for (int i = 0; i <= 4; i++) {
                float y = top + (bot - top) * i / 4f;
                c.drawLine(left, y, right, y, grid);
                if (i < 4) c.drawText(String.valueOf(100 - i * 25), right + 6 * d, y + 3 * d, axis);
            }
            float x = 0;
            x = key(c, "CPU", Ui.CPU, x, 8 * d, d);
            if (s.hasGpu()) x = key(c, "GPU", Ui.GPU, x, 8 * d, d);
            key(c, "RAM", Ui.RAM, x, 8 * d, d);
            String w = "LAST " + (Sampler.N * Prefs.rateMs(Prefs.get(getContext())) / 1000) + "s";
            c.drawText(w, getWidth() - legend.measureText(w), 8 * d + 3.5f * d, legend);
            series(c, s.hRam, Ui.RAM, left, top, right, bot);
            if (s.hasGpu()) series(c, s.hGpu, Ui.GPU, left, top, right, bot);
            series(c, s.hCpu, Ui.CPU, left, top, right, bot);
        }

        private float key(Canvas c, String t, int col, float x, float y, float d) {
            fill.setShader(null);
            fill.setColor(col);
            c.drawRoundRect(x, y - 1.5f * d, x + 10 * d, y + 1.5f * d, d, d, fill);
            c.drawText(t, x + 14 * d, y + 3.5f * d, legend);
            return x + 14 * d + legend.measureText(t) + 14 * d;
        }

        private void series(Canvas c, float[] h, int col, float x0, float y0, float x1, float y1) {
            int n = s.count;
            if (n < 2) return;
            float step = (x1 - x0) / (Sampler.N - 1);
            p.reset();
            float px = 0, py = 0;
            for (int i = 0; i < n; i++) {
                int idx = Sampler.N - n + i;
                float x = x0 + idx * step, y = y1 - (y1 - y0) * h[idx] / 100f;
                if (i == 0) p.moveTo(x, y);
                else { float mx = (px + x) / 2; p.cubicTo(mx, py, mx, y, x, y); }
                px = x; py = y;
            }
            f.set(p);
            f.lineTo(x1, y1);
            f.lineTo(x0 + (Sampler.N - n) * step, y1);
            f.close();
            fill.setShader(new LinearGradient(0, y0, 0, y1, Ui.a(col, 0x40), Ui.a(col, 0), Shader.TileMode.CLAMP));
            c.drawPath(f, fill);
            fill.setShader(null);
            line.setColor(col);
            c.drawPath(p, line);
            fill.setColor(Ui.a(col, 0x40));
            c.drawCircle(px, py, line.getStrokeWidth() * 4f, fill);
            fill.setColor(col);
            c.drawCircle(px, py, line.getStrokeWidth() * 1.7f, fill);
        }
    }

    // ------------------------------------------------------------------ engage button
    static final class Engage extends View {
        private boolean on;
        private final Paint bg = Ui.paint(Ui.CARD2), stroke = Ui.paint(0), txt = Ui.text(Ui.TEXT, Ui.HEAD, 10),
                sub = Ui.text(Ui.DIM, Ui.MONO, 10), shine = Ui.paint(0);
        private final RectF r = new RectF();
        private final Path clip = new Path();

        Engage(Context c) {
            super(c);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Ui.dp(c, 1.5f));
            txt.setTextSize(Ui.dp(c, 17));
            txt.setLetterSpacing(0.28f);
            txt.setTextAlign(Paint.Align.CENTER);
            sub.setTextSize(Ui.dp(c, 9));
            sub.setLetterSpacing(0.2f);
            sub.setTextAlign(Paint.Align.CENTER);
            setClickable(true);
        }

        void setOn(boolean v) { if (on != v) { on = v; invalidate(); } }

        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) animate().scaleX(0.97f).scaleY(0.97f).setDuration(80).start();
            if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) animate().scaleX(1f).scaleY(1f).setDuration(160).start();
            if (a == MotionEvent.ACTION_UP) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            return super.onTouchEvent(e);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), d = Ui.dp(getContext(), 1), rad = h / 2;
            r.set(d, d, w - d, h - d);
            LinearGradient g = new LinearGradient(0, 0, w, 0, Ui.CPU, Ui.GPU, Shader.TileMode.CLAMP);
            if (on) {
                bg.setShader(g);
                c.drawRoundRect(r, rad, rad, bg);
                bg.setShader(null);
            } else {
                bg.setColor(Ui.CARD2);
                c.drawRoundRect(r, rad, rad, bg);
                stroke.setShader(g);
                c.drawRoundRect(r, rad, rad, stroke);
            }
            float t = (SystemClock.uptimeMillis() % 2600) / 2600f, sx = -w * 0.3f + t * w * 1.6f;
            shine.setShader(new LinearGradient(sx - w * 0.15f, 0, sx + w * 0.15f, 0,
                    new int[]{0, on ? 0x40FFFFFF : 0x1AFFFFFF, 0}, null, Shader.TileMode.CLAMP));
            c.save();
            clip.reset();
            clip.addRoundRect(r, rad, rad, Path.Direction.CW);
            c.clipPath(clip);
            c.drawRect(r, shine);
            c.restore();
            txt.setColor(on ? 0xFF05060A : Ui.TEXT);
            sub.setColor(on ? 0xB005060A : Ui.DIM);
            c.drawText(on ? "HUD ONLINE" : "ENGAGE HUD", w / 2, h / 2 + 1 * d, txt);
            c.drawText(on ? "TAP TO DISENGAGE" : "FLOATS OVER EVERY APP", w / 2, h / 2 + 15 * d, sub);
            postInvalidateOnAnimation();
        }
    }

    // ------------------------------------------------------------------ segmented control
    static final class Segmented extends View {
        private final String[] opts;
        private int sel;
        private float pos;
        private IntListener l;
        private final Paint track = Ui.paint(Ui.CARD2), hi = Ui.paint(0), hiS = Ui.paint(0), txt = Ui.text(Ui.DIM, Ui.MONO, 10);
        private final RectF r = new RectF();

        Segmented(Context c, int accent, String... opts) {
            super(c);
            this.opts = opts;
            hi.setColor(Ui.a(accent, 0x24));
            hiS.setStyle(Paint.Style.STROKE);
            hiS.setStrokeWidth(Ui.dp(c, 1.2f));
            hiS.setColor(Ui.a(accent, 0xC0));
            txt.setTextSize(Ui.dp(c, 10.5f));
            txt.setLetterSpacing(0.12f);
            txt.setTextAlign(Paint.Align.CENTER);
        }

        void set(int i, IntListener l) { sel = i; pos = i; this.l = l; invalidate(); }

        void select(int i) { if (i != sel) { sel = i; invalidate(); } }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), (int) Ui.dp(getContext(), 40));
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                int i = Math.max(0, Math.min(opts.length - 1, (int) (e.getX() / (getWidth() / (float) opts.length))));
                if (i != sel) {
                    sel = i;
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    if (l != null) l.on(i);
                    invalidate();
                }
            }
            return true;
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), d = Ui.dp(getContext(), 1), seg = w / opts.length;
            r.set(0, 0, w, h);
            c.drawRoundRect(r, 12 * d, 12 * d, track);
            pos += (sel - pos) * 0.25f;
            r.set(pos * seg + 3 * d, 3 * d, pos * seg + seg - 3 * d, h - 3 * d);
            c.drawRoundRect(r, 9 * d, 9 * d, hi);
            c.drawRoundRect(r, 9 * d, 9 * d, hiS);
            for (int i = 0; i < opts.length; i++) {
                txt.setColor(i == sel ? Ui.TEXT : Ui.DIM);
                c.drawText(opts[i], seg * i + seg / 2, h / 2 + txt.getTextSize() * 0.36f, txt);
            }
            if (Math.abs(sel - pos) > 0.002f) postInvalidateOnAnimation(); else pos = sel;
        }
    }

    // ------------------------------------------------------------------ metric chip
    static final class Chip extends View {
        private final String label;
        private final int color;
        boolean on;
        private Runnable l;
        private final Paint bg = Ui.paint(0), st = Ui.paint(0), txt = Ui.text(0, Ui.HEAD, 10), dot = Ui.paint(0);
        private final RectF r = new RectF();

        Chip(Context c, String label, int color) {
            super(c);
            this.label = label;
            this.color = color;
            st.setStyle(Paint.Style.STROKE);
            st.setStrokeWidth(Ui.dp(c, 1.2f));
            txt.setTextSize(Ui.dp(c, 12));
            txt.setLetterSpacing(0.16f);
        }

        void set(boolean on, Runnable l) { this.on = on; this.l = l; invalidate(); }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), (int) Ui.dp(getContext(), 40));
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                on = !on;
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                invalidate();
                if (l != null) l.run();
            }
            return true;
        }

        @Override protected void onDraw(Canvas c) {
            float d = Ui.dp(getContext(), 1), w = getWidth(), h = getHeight();
            r.set(d, d, w - d, h - d);
            bg.setColor(on ? Ui.a(color, 0x1E) : Ui.CARD2);
            c.drawRoundRect(r, 12 * d, 12 * d, bg);
            st.setColor(on ? Ui.a(color, 0xB0) : Ui.LINE);
            c.drawRoundRect(r, 12 * d, 12 * d, st);
            float tw = txt.measureText(label), x = (w - tw - 12 * d) / 2;
            dot.setColor(on ? color : Ui.FAINT);
            c.drawCircle(x + 3 * d, h / 2, 3.5f * d, dot);
            txt.setColor(on ? Ui.TEXT : Ui.DIM);
            c.drawText(label, x + 12 * d, h / 2 + txt.getTextSize() * 0.36f, txt);
        }
    }

    // ------------------------------------------------------------------ slider
    static final class Slider extends View {
        private final int min, max;
        private int val;
        private IntListener l;
        private final Paint track = Ui.paint(Ui.CARD2), fill = Ui.paint(0), thumb = Ui.paint(Ui.TEXT), glow = Ui.paint(0),
                txt = Ui.text(Ui.TEXT, Ui.MONO, 10);

        Slider(Context c, int min, int max) {
            super(c);
            this.min = min;
            this.max = max;
            glow.setColor(Ui.a(Ui.CPU, 0x40));
            txt.setTextSize(Ui.dp(c, 11));
            txt.setTextAlign(Paint.Align.RIGHT);
        }

        void set(int v, IntListener l) { val = v; this.l = l; invalidate(); }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), (int) Ui.dp(getContext(), 40));
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            float d = Ui.dp(getContext(), 1), x0 = 12 * d, x1 = getWidth() - 54 * d;
            getParent().requestDisallowInterceptTouchEvent(true);
            int v = Math.round(min + (max - min) * Math.max(0, Math.min(1, (e.getX() - x0) / (x1 - x0))));
            if (v != val) {
                val = v;
                if (v % 10 == 0) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                invalidate();
            }
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                getParent().requestDisallowInterceptTouchEvent(false);
                if (l != null) l.on(val);
            }
            return true;
        }

        @Override protected void onDraw(Canvas c) {
            float d = Ui.dp(getContext(), 1), x0 = 12 * d, x1 = getWidth() - 54 * d, cy = getHeight() / 2f;
            float f = (val - min) / (float) (max - min), x = x0 + (x1 - x0) * f;
            c.drawRoundRect(x0, cy - 2.5f * d, x1, cy + 2.5f * d, 3 * d, 3 * d, track);
            fill.setShader(new LinearGradient(x0, 0, x1, 0, Ui.CPU, Ui.GPU, Shader.TileMode.CLAMP));
            c.drawRoundRect(x0, cy - 2.5f * d, x, cy + 2.5f * d, 3 * d, 3 * d, fill);
            c.drawCircle(x, cy, 12 * d, glow);
            c.drawCircle(x, cy, 7.5f * d, thumb);
            c.drawText(val + "%", getWidth(), cy + 4 * d, txt);
        }
    }
}
