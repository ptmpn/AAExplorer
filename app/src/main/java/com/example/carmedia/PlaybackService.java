package com.example.carmedia;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.media.MediaDescription;
import android.media.MediaMetadata;
import android.media.browse.MediaBrowser;
import android.os.Bundle;
import android.os.Process;
import android.service.media.MediaBrowserService;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps sound playing when the screen is gone and gives Android Auto a media card to
 * show and control it. It offers sound controls only, never a picture.
 */
public class PlaybackService extends MediaBrowserService {
    private static final String CHANNEL = "playback";
    private static final String ANDROID_AUTO = "com.google.android.projection.gearhead";
    private static PlaybackService running;

    private Browser browser;

    /** Posts the card again; the phone only rereads the title and picture when it is. */
    static void refresh() {
        if (running == null) return;
        running.getSystemService(NotificationManager.class).notify(1, running.notification());
    }

    static void stop() {
        if (running == null) return;
        running.stopForeground(STOP_FOREGROUND_REMOVE);
        running.stopSelf();
    }

    @Override public void onCreate() {
        super.onCreate();
        running = this;
        browser = Browser.get(this);
        setSessionToken(browser.session.getSessionToken());
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "Playback", NotificationManager.IMPORTANCE_LOW));
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        return START_NOT_STICKY;
    }

    private Notification notification() {
        MediaMetadata now = browser.session.getController().getMetadata();
        String title = now == null ? null : now.getString(MediaMetadata.METADATA_KEY_TITLE);
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Bitmap picture = now == null ? null
                : now.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        return new Notification.Builder(this, CHANNEL)
                .setLargeIcon(picture)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title == null ? getString(R.string.app_name) : title)
                .setContentIntent(open)
                .setStyle(new Notification.MediaStyle()
                        .setMediaSession(browser.session.getSessionToken()))
                .build();
    }

    /** Only this app, the system and Android Auto may browse or control playback. */
    @Override public BrowserRoot onGetRoot(String client, int uid, Bundle hints) {
        boolean allowed = uid == Process.myUid() || uid == Process.SYSTEM_UID
                || ANDROID_AUTO.equals(client);
        return allowed ? new BrowserRoot("root", null) : null;
    }

    @Override public void onLoadChildren(String parent, Result<List<MediaBrowser.MediaItem>> result) {
        List<MediaBrowser.MediaItem> items = new ArrayList<>();
        MediaMetadata now = browser.session.getController().getMetadata();
        if (now != null) {
            items.add(new MediaBrowser.MediaItem(new MediaDescription.Builder()
                    .setMediaId("now")
                    .setTitle(now.getString(MediaMetadata.METADATA_KEY_TITLE))
                    .setSubtitle(now.getString(MediaMetadata.METADATA_KEY_ARTIST))
                    .build(), MediaBrowser.MediaItem.FLAG_PLAYABLE));
        }
        result.sendResult(items);
    }

    @Override public void onDestroy() {
        running = null;
        browser.serviceStopped();
        super.onDestroy();
    }
}
