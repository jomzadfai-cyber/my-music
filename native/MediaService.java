package com.mymusic.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.IBinder;

public class MediaService extends Service {
    static final String CH = "gh_playback";
    static final int ID = 7;
    static final String A_PREV = "gh.PREV";
    static final String A_TOGGLE = "gh.TOGGLE";
    static final String A_NEXT = "gh.NEXT";
    static final String A_STOP = "gh.STOP";

    static MediaService inst;
    static String title = "";
    static String artist = "";
    static boolean playing = false;

    private MediaSession session;
    private boolean everFg = false;
    private boolean fg = false;

    static void update(Context ctx, String t, String a, boolean p) {
        title = t == null ? "" : t;
        artist = a == null ? "" : a;
        playing = p;
        if (inst != null) {
            inst.refresh();
            return;
        }
        try {
            Intent i = new Intent(ctx, MediaService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                ctx.startForegroundService(i);
            } else {
                ctx.startService(i);
            }
        } catch (Exception e) {
            // the system may refuse to start it from the background
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        inst = this;
        session = new MediaSession(this, "GAGAHERO");
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setCallback(new MediaSession.Callback() {
            @Override
            public void onPlay() {
                MusicScanPlugin.send("play");
            }

            @Override
            public void onPause() {
                MusicScanPlugin.send("pause");
            }

            @Override
            public void onSkipToNext() {
                MusicScanPlugin.send("next");
            }

            @Override
            public void onSkipToPrevious() {
                MusicScanPlugin.send("prev");
            }
        });
        session.setActive(true);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, "GAGAHERO", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).createNotificationChannel(ch);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent == null ? null : intent.getAction();
        if (A_STOP.equals(a)) {
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (A_TOGGLE.equals(a)) {
            MusicScanPlugin.send(playing ? "pause" : "play");
        } else if (A_NEXT.equals(a)) {
            MusicScanPlugin.send("next");
        } else if (A_PREV.equals(a)) {
            MusicScanPlugin.send("prev");
        }
        refresh();
        return START_NOT_STICKY;
    }

    void refresh() {
        PlaybackState state = new PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS)
            .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
            .build();
        session.setPlaybackState(state);
        session.setMetadata(new MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
            .build());
        Notification n = build();
        if (playing || !everFg) {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(ID, n);
            }
            everFg = true;
            fg = true;
        }
        if (!playing && fg) {
            stopForeground(false);
            fg = false;
        }
        ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).notify(ID, n);
    }

    private int piFlags() {
        return Build.VERSION.SDK_INT >= 23
            ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            : PendingIntent.FLAG_UPDATE_CURRENT;
    }

    private PendingIntent svc(String action) {
        Intent i = new Intent(this, MediaService.class);
        i.setAction(action);
        return PendingIntent.getService(this, action.hashCode(), i, piFlags());
    }

    private Notification build() {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CH)
            : new Notification.Builder(this);
        int icon = getResources().getIdentifier("ic_stat_gh", "drawable", getPackageName());
        if (icon == 0) {
            icon = android.R.drawable.ic_media_play;
        }
        b.setSmallIcon(icon);
        b.setContentTitle(title.length() > 0 ? title : "GAGAHERO");
        b.setContentText(artist);
        b.setColor(0xFFFFB454);
        b.setOnlyAlertOnce(true);
        b.setShowWhen(false);
        b.setOngoing(playing);
        b.setVisibility(Notification.VISIBILITY_PUBLIC);
        b.setDeleteIntent(svc(A_STOP));
        Intent open = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (open != null) {
            b.setContentIntent(PendingIntent.getActivity(this, 0, open, piFlags()));
        }
        b.addAction(android.R.drawable.ic_media_previous, "ก่อนหน้า", svc(A_PREV));
        b.addAction(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
            playing ? "หยุด" : "เล่น", svc(A_TOGGLE));
        b.addAction(android.R.drawable.ic_media_next, "ถัดไป", svc(A_NEXT));
        b.setStyle(new Notification.MediaStyle()
            .setMediaSession(session.getSessionToken())
            .setShowActionsInCompactView(0, 1, 2));
        return b.build();
    }

    @Override
    public void onDestroy() {
        inst = null;
        if (session != null) {
            session.release();
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
