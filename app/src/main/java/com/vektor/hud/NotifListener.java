package com.vektor.hud;

import android.app.Notification;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

public class NotifListener extends NotificationListenerService {
    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        OverlayService o = OverlayService.inst;
        int mode = Prefs.get(this).getInt(Prefs.NOTIF, 0);
        if (o == null || mode == 0 || getPackageName().equals(sbn.getPackageName())) return;
        Notification n = sbn.getNotification();
        if ((n.flags & (Notification.FLAG_ONGOING_EVENT | Notification.FLAG_FOREGROUND_SERVICE | Notification.FLAG_GROUP_SUMMARY)) != 0) return;
        Bundle x = n.extras;
        CharSequence t = x.getCharSequence(Notification.EXTRA_TITLE), b = x.getCharSequence(Notification.EXTRA_TEXT);
        if (t == null && b == null) return;
        PackageManager pm = getPackageManager();
        String app = sbn.getPackageName();
        Drawable icon = null;
        try { app = pm.getApplicationLabel(pm.getApplicationInfo(sbn.getPackageName(), 0)).toString(); icon = pm.getApplicationIcon(sbn.getPackageName()); }
        catch (Exception ignored) {}
        String title = mode == 2 ? (t != null ? t.toString() : app) : "New notification";
        String body = mode == 2 && b != null ? b.toString() : "";
        final String fa = app; final Drawable fi = icon;
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            OverlayService s = OverlayService.inst;
            if (s != null) s.showNotif(fa, fi, title, body, n.contentIntent);
        });
    }
}
