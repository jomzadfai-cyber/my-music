package com.mymusic.app;

import android.Manifest;
import android.database.Cursor;
import android.os.Build;
import android.provider.MediaStore;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

@CapacitorPlugin(
    name = "MusicScan",
    permissions = {
        @Permission(alias = "audio", strings = { Manifest.permission.READ_MEDIA_AUDIO }),
        @Permission(alias = "legacy", strings = { Manifest.permission.READ_EXTERNAL_STORAGE }),
        @Permission(alias = "notif", strings = { Manifest.permission.POST_NOTIFICATIONS })
    }
)
public class MusicScanPlugin extends Plugin {

    static MusicScanPlugin instance;

    @Override
    public void load() {
        instance = this;
    }

    static void send(String action) {
        MusicScanPlugin p = instance;
        if (p == null) return;
        JSObject o = new JSObject();
        o.put("action", action);
        p.notifyListeners("mediaCommand", o);
    }

    @PluginMethod
    public void setNowPlaying(PluginCall call) {
        String title = call.getString("title", "");
        String artist = call.getString("artist", "");
        boolean playing = Boolean.TRUE.equals(call.getBoolean("playing", false));
        MediaService.update(getContext(), title, artist, playing);
        call.resolve();
    }

    @PluginMethod
    public void askNotif(PluginCall call) {
        if (Build.VERSION.SDK_INT < 33 || getPermissionState("notif") == PermissionState.GRANTED) {
            call.resolve();
        } else {
            requestPermissionForAlias("notif", call, "afterNotif");
        }
    }

    @PermissionCallback
    private void afterNotif(PluginCall call) {
        call.resolve();
    }

    private String permAlias() {
        return Build.VERSION.SDK_INT >= 33 ? "audio" : "legacy";
    }

    @PluginMethod
    public void scan(PluginCall call) {
        if (getPermissionState(permAlias()) != PermissionState.GRANTED) {
            requestPermissionForAlias(permAlias(), call, "afterPermission");
        } else {
            doScan(call);
        }
    }

    @PermissionCallback
    private void afterPermission(PluginCall call) {
        if (getPermissionState(permAlias()) == PermissionState.GRANTED) {
            doScan(call);
        } else {
            call.reject("permission denied");
        }
    }

    private void doScan(PluginCall call) {
        try {
            String[] proj = {
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.DATA
            };
            String sel = MediaStore.Audio.Media.IS_MUSIC + " != 0";
            JSArray out = new JSArray();
            Cursor c = getContext().getContentResolver().query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, proj, sel, null, null);
            if (c != null) {
                try {
                    while (c.moveToNext()) {
                        String path = c.getString(5);
                        if (path == null) continue;
                        JSObject o = new JSObject();
                        o.put("id", String.valueOf(c.getLong(0)));
                        o.put("title", c.getString(1));
                        o.put("artist", c.getString(2));
                        o.put("album", c.getString(3));
                        o.put("duration", c.getLong(4));
                        o.put("path", path);
                        out.put(o);
                    }
                } finally {
                    c.close();
                }
            }
            JSObject res = new JSObject();
            res.put("tracks", out);
            call.resolve(res);
        } catch (Exception e) {
            call.reject("scan failed: " + e.getMessage());
        }
    }
}
