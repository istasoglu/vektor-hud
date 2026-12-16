package com.vektor.hud;

import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/** Notification banner that slides in over any app. */
@SuppressLint("ViewConstructor")
final class NotifBanner extends View {
    private static final long LIFE = 4500;
    private final WindowManager wm;
    private final String app, title, text;
    private final Drawable icon;
    private final PendingIntent pi;
    private final float d;
    private final Paint bg = Ui.paint(0xF20A0D14), stroke = Ui.paint(0), fill = Ui.paint(0);
    private final TextPaint pApp = new TextPaint(Ui.text(Ui.CPU, Ui.HEAD, 10)), pTitle = new TextPaint(Ui.text(Ui.TEXT, Ui.BODY, 13)),
            pText = new TextPaint(Ui.text(Ui.DIM, Ui.BODY, 12)), pNow = new TextPaint(Ui.text(Ui.DIM, Ui.MONO, 9));
    private final RectF r = new RectF();
    private long born;
    private boolean gone;

    NotifBanner(Context c, WindowManager wm, String app, Drawable icon, String title, String text, PendingIntent pi) {
        super(c);
        this.wm = wm; this.app = app; this.icon = icon; this.title = title; this.text = text; this.pi = pi;
        d = c.getResources().getDisplayMetrics().density;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(1f, d));
        pApp.setTextSize(9.5f * d); pApp.setLetterSpacing(0.16f);
        pTitle.setTextSize(13.5f * d); pTitle.setFakeBoldText(true);
        pText.setTextSize(12.5f * d);
        pNow.setTextSize(9 * d);
    }

    void show() {
        int sw = getResources().getDisplayMetrics().widthPixels;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                Math.min(sw - (int) (24 * d), (int) (380 * d)), (int) ((text.isEmpty() ? 62 : 74) * d),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = (int) (30 * d);
        if (Build.VERSION.SDK_INT >= 28)
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        try { wm.addView(this, lp); } catch (Exception e) { gone = true; return; }
        born = SystemClock.uptimeMillis();
        setTranslationY(-90 * d); setAlpha(0f);
        animate().translationY(0).alpha(1f).setDuration(320).setInterpolator(new OvershootInterpolator(1.1f)).start();
        postDelayed(() -> dismiss(false), LIFE);
    }

    void dismiss(boolean now) {
        if (gone) return;
        gone = true;
        if (now) { remove(); return; }
        animate().translationY(-90 * d).alpha(0f).setDuration(220).setInterpolator(new DecelerateInterpolator())
                .withEndAction(this::remove).start();
    }

    private void remove() { try { wm.removeView(this); } catch (Exception ignored) {} }

    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_UP) {
            if (pi != null) try {
                if (Build.VERSION.SDK_INT >= 34) {
                    android.app.ActivityOptions o = android.app.ActivityOptions.makeBasic();
                    o.setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                    pi.send(getContext(), 0, null, null, null, null, o.toBundle());
                } else pi.send();
            } catch (Exception ignored) {}
            dismiss(false);
        }
        return true;
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), rad = 18 * d;
        r.set(0, 0, w, h);
        c.drawRoundRect(r, rad, rad, bg);
        r.inset(d / 2, d / 2);
        stroke.setShader(new LinearGradient(0, 0, w, h, Ui.a(Ui.CPU, 0xB0), Ui.a(Ui.GPU, 0xB0), Shader.TileMode.CLAMP));
        c.drawRoundRect(r, rad, rad, stroke);

        float is = 38 * d, ix = 13 * d, iy = (h - is) / 2;
        fill.setColor(Ui.CARD2);
        c.drawCircle(ix + is / 2, iy + is / 2, is / 2, fill);
        if (icon != null) {
            int pad = (int) (5 * d);
            icon.setBounds((int) ix + pad, (int) iy + pad, (int) (ix + is) - pad, (int) (iy + is) - pad);
            icon.draw(c);
        }

        float tx = ix + is + 12 * d, right = w - 14 * d, avail = right - tx;
        String now = "NOW";
        float nw = pNow.measureText(now);
        boolean two = !text.isEmpty();
        float y0 = two ? h / 2 - 13 * d : h / 2 - 5 * d;
        pApp.setColor(Ui.CPU);
        c.drawText(TextUtils.ellipsize(app.toUpperCase(), pApp, avail - nw - 8 * d, TextUtils.TruncateAt.END).toString(), tx, y0, pApp);
        c.drawText(now, right - nw, y0, pNow);
        c.drawText(TextUtils.ellipsize(title, pTitle, avail, TextUtils.TruncateAt.END).toString(), tx, y0 + 17 * d, pTitle);
        if (two) c.drawText(TextUtils.ellipsize(text.replace('\n', ' '), pText, avail, TextUtils.TruncateAt.END).toString(), tx, y0 + 33 * d, pText);

        // life bar
        float k = Math.max(0f, 1f - (SystemClock.uptimeMillis() - born) / (float) LIFE);
        fill.setShader(new LinearGradient(rad, 0, w - rad, 0, Ui.CPU, Ui.GPU, Shader.TileMode.CLAMP));
        c.drawRect(rad, h - 2.2f * d, rad + (w - 2 * rad) * k, h - 0.8f * d, fill);
        fill.setShader(null);
        if (!gone) postInvalidateOnAnimation();
    }
}
