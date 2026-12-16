package com.vektor.hud;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class HudTile extends TileService {
    @Override public void onStartListening() { update(); }

    @Override public void onClick() {
        if (OverlayService.running) {
            OverlayService.stop(this);
            update(false);
            return;
        }
        if (Settings.canDrawOverlays(this)) {
            try {
                OverlayService.start(this);
                update(true);
                return;
            } catch (Exception ignored) { }
        }
        Intent i = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("engage", true);
        if (Build.VERSION.SDK_INT >= 34)
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE));
        else startActivityAndCollapse(i);
    }

    private void update() { update(OverlayService.running); }

    private void update(boolean on) {
        Tile t = getQsTile();
        if (t == null) return;
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        if (Build.VERSION.SDK_INT >= 29) t.setSubtitle(on ? "Online" : "Offline");
        t.updateTile();
    }
}
