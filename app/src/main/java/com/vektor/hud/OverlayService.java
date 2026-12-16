package com.vektor.hud;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.service.quicksettings.TileService;
import android.content.ComponentName;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.WindowManager;

import java.util.Locale;

public class OverlayService extends Service implements Sampler.Listener, SharedPreferences.OnSharedPreferenceChangeListener {
    static final String STOP = "com.vektor.hud.STOP";
    private static final String CH = "hud";
    private static final int ID = 7;
    static volatile boolean running;
    static OverlayService inst;
    private NotifBanner banner;

    private WindowManager wm;
    private OverlayView view;
    private WindowManager.LayoutParams lp;
    private SharedPreferences p;
    private Sampler sampler;
    private Notification.Builder nb;
    private int tick;

    static void start(Context c) {
        Intent i = new Intent(c, OverlayService.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    static void stop(Context c) { c.stopService(new Intent(c, OverlayService.class)); }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        startFg();
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return; }
        running = true;
        inst = this;
        p = Prefs.get(this);
        sampler = Sampler.get(this);
        sampler.setRate(Prefs.rateMs(p));
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        view = new OverlayView(this, p);
        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = p.getInt(Prefs.X, (int) Ui.dp(this, 16));
        lp.y = p.getInt(Prefs.Y, (int) Ui.dp(this, 72));
        if (Build.VERSION.SDK_INT >= 28)
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        applyLock();
        attachTouch();
        try {
            wm.addView(view, lp);
        } catch (Exception e) { stopSelf(); return; }
        sampler.add(this);
        p.registerOnSharedPreferenceChangeListener(this);
        refreshTile();
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && STOP.equals(i.getAction())) stopSelf();
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        running = false;
        inst = null;
        if (banner != null) banner.dismiss(true);
        if (sampler != null) sampler.remove(this);
        if (p != null) p.unregisterOnSharedPreferenceChangeListener(this);
        if (view != null && view.isAttachedToWindow()) wm.removeView(view);
        refreshTile();
        super.onDestroy();
    }

    private void refreshTile() {
        if (Build.VERSION.SDK_INT >= 24)
            TileService.requestListeningState(this, new ComponentName(this, HudTile.class));
    }

    // ---------- notification ----------
    private void startFg() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null) {
            NotificationChannel ch = new NotificationChannel(CH, "Overlay status", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Shown while the VEKTOR overlay is on screen");
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        int fl = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), fl);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, OverlayService.class).setAction(STOP), fl);
        nb = (Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this))
                .setSmallIcon(R.drawable.ic_stat)
                .setColor(Ui.CPU)
                .setContentTitle("HUD online")
                .setContentText("Reading sensors…")
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_SERVICE)
                .addAction(new Notification.Action.Builder(null, "Disengage", stop).build());
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(ID, nb.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(ID, nb.build());
    }

    @Override public void onSample() {
        view.invalidate();
        if (++tick % 5 == 1) {
            String g = sampler.gpu >= 0 ? Math.round(sampler.gpu) + "%" : "n/a";
            nb.setContentText(String.format(Locale.US, "CPU %d%%  ·  GPU %s  ·  RAM %d%%",
                    Math.round(sampler.cpu), g, Math.round(sampler.ram)));
            getSystemService(NotificationManager.class).notify(ID, nb.build());
        }
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences sp, String key) {
        if (key == null || Prefs.X.equals(key) || Prefs.Y.equals(key)) return;
        sampler.setRate(Prefs.rateMs(p));
        view.applyPrefs();
        if (Prefs.LOCK.equals(key) || Prefs.ALPHA.equals(key)) {
            applyLock();
            wm.updateViewLayout(view, lp);
        }
    }

    /** Click-through needs window alpha <= 0.8 or Android 12+ blocks touches underneath. */
    private void applyLock() {
        boolean lock = p.getBoolean(Prefs.LOCK, false);
        if (lock) {
            lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            lp.alpha = 0.8f;
        } else {
            lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            lp.alpha = 1f;
        }
    }

    // ---------- drag / tap ----------
    @SuppressLint("ClickableViewAccessibility")
    private void attachTouch() {
        final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        view.setOnTouchListener(new android.view.View.OnTouchListener() {
            float dx, dy, sx, sy;
            boolean drag, longed;
            final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
            final Runnable lp2 = () -> {
                if (drag) return;
                longed = true;
                view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                setMini(!p.getBoolean(Prefs.MINI, false));
            };

            @Override public boolean onTouch(android.view.View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX(); sy = e.getRawY();
                        dx = lp.x - sx; dy = lp.y - sy;
                        drag = false; longed = false;
                        h.postDelayed(lp2, ViewConfiguration.getLongPressTimeout());
                        v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (!drag && Math.hypot(e.getRawX() - sx, e.getRawY() - sy) > slop) { drag = true; h.removeCallbacks(lp2); }
                        if (drag) {
                            Point sz = screen();
                            lp.x = clamp((int) (e.getRawX() + dx), 0, sz.x - v.getWidth());
                            lp.y = clamp((int) (e.getRawY() + dy), 0, sz.y - v.getHeight());
                            wm.updateViewLayout(v, lp);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        h.removeCallbacks(lp2);
                        v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
                        if (longed) return true;
                        if (drag && !p.getBoolean(Prefs.MINI, false) && p.getInt(Prefs.STYLE, 0) == OverlayView.SIDE) {
                            Point sz = screen();
                            lp.x = (lp.x + v.getWidth() / 2 < sz.x / 2) ? 0 : sz.x - v.getWidth();
                            wm.updateViewLayout(v, lp);
                        }
                        if (drag) p.edit().putInt(Prefs.X, lp.x).putInt(Prefs.Y, lp.y).apply();
                        else if (e.getActionMasked() == MotionEvent.ACTION_UP && p.getBoolean(Prefs.MINI, false))
                            setMini(false);
                        else if (e.getActionMasked() == MotionEvent.ACTION_UP)
                            p.edit().putInt(Prefs.STYLE, (p.getInt(Prefs.STYLE, 0) + 1) % 4).apply();
                        return true;
                }
                return false;
            }
        });
    }

    private void setMini(boolean on) {
        Point sz = screen();
        if (on) {
            int d = (int) Math.ceil(34 * OverlayView.SCALES[Math.max(0, Math.min(2, p.getInt(Prefs.SIZE, 1)))] * getResources().getDisplayMetrics().density);
            lp.x = (lp.x + view.getWidth() / 2 < sz.x / 2) ? 0 : sz.x - d;
            lp.y = clamp(lp.y, 0, sz.y - d);
        } else {
            lp.x = Math.min(lp.x, Math.max(0, sz.x - view.getWidth() * 3));
        }
        p.edit().putBoolean(Prefs.MINI, on).putInt(Prefs.X, lp.x).putInt(Prefs.Y, lp.y).apply();
        try { wm.updateViewLayout(view, lp); } catch (Exception ignored) {}
        view.setScaleX(0.6f); view.setScaleY(0.6f);
        view.animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(new android.view.animation.OvershootInterpolator()).start();
    }

    void showNotif(String app, android.graphics.drawable.Drawable icon, String title, String text, android.app.PendingIntent pi) {
        if (banner != null) banner.dismiss(true);
        banner = new NotifBanner(this, wm, app, icon, title, text, pi);
        banner.show();
    }

    private Point screen() {
        Point pt = new Point();
        if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Rect b = wm.getCurrentWindowMetrics().getBounds();
            pt.set(b.width(), b.height());
        } else wm.getDefaultDisplay().getRealSize(pt);
        return pt;
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(Math.max(lo, hi), v)); }
}
