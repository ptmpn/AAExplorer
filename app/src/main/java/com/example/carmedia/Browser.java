package com.example.carmedia;

import android.annotation.SuppressLint;
import android.app.Presentation;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.content.Context;
import android.content.Intent;
import android.content.MutableContextWrapper;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.Message;
import android.view.Display;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tabs, bookmarks and the media session. Lives as long as the app process, not the
 * screen, so sound carries on when Android Auto takes the window away.
 */
final class Browser {
    /** What the screen has to react to. */
    interface Ui {
        void onBrowserChanged();
        void onProgress();
        void onEnterFullscreen(View video);
        void onExitFullscreen();
        /** A shared page is about to show: nothing should be left lying over it. */
        void onShared();
    }

    final class Tab {
        WebView web;
        String url = "";
        String title = "";
        Bitmap icon;
        int progress = 100;
        /** Ask sites for the pages they give a computer. */
        /** Pixel density the page was created for. */
        int dpi;
        /** The script that sizes this tab's page, run again for every page it loads. */
        String fit;

        String label() {
            if (!title.isEmpty()) return title;
            String host = url.isEmpty() ? null : Uri.parse(url).getHost();
            return host == null ? "New tab" : host;
        }
    }

    static final int MAX_TABS = 8;
    private static final String DEFAULT_BOOKMARKS =
            "https://m.youtube.com/\tYouTube\n"
            + "https://www.monomax.me/\tMonomax\n"
            + "https://www.netflix.com/\tNetflix\n"
            + "https://play.hbomax.com/\tHBO Max\n";

    /** Reports the audible video or audio element and remembers it for the play button. */
    private static final String PROBE =
            "(function(){"
            + "var all=[].slice.call(document.querySelectorAll('video,audio'));"
            + "var on=all.filter(function(e){return !e.paused&&!e.ended&&!e.muted;})[0];"
            + "if(on)window.__carMedia=on;"
            + "var el=on||window.__carMedia;if(!el||!el.isConnected)return null;"
            + "var md=navigator.mediaSession&&navigator.mediaSession.metadata;"
            + "var art=md&&md.artwork&&md.artwork.length"
            + "?md.artwork[md.artwork.length-1].src:'';"
            + "var yt=/(^|\\.)youtube\\.com$/.test(location.hostname)"
            + "&&/(?:[?&]v=|\\/shorts\\/)([\\w-]{11})/.exec(location.href);"
            + "if(!art&&yt)art='https://i.ytimg.com/vi/'+yt[1]+'/hqdefault.jpg';"
            + "var og=document.querySelector('meta[property=\"og:image\"]');"
            + "art=art||el.poster||(og&&og.content)||'';"
            + "return {art:art,playing:!!on,title:(md&&md.title)||document.title,"
            + "artist:(md&&md.artist)||location.hostname,"
            + "position:el.currentTime||0,duration:isFinite(el.duration)?el.duration:0};"
            + "})()";
    private static final String PLAY =
            "(function(){var e=window.__carMedia;if(e)e.play();})()";
    private static final String PAUSE =
            "[].slice.call(document.querySelectorAll('video,audio'))"
            + ".forEach(function(e){if(!e.muted)e.pause();})";

    /** How far the car's next and previous buttons move through what is playing. */
    private static final int JUMP_SECONDS = 10;
    /** How long a button is held before it repeats, and how often it then does. */
    private static final int HOLD_MS = 600;
    private static final int REPEAT_MS = 400;
    /** The longest gap between two presses that still counts as a double press. */
    private static final int DOUBLE_MS = 500;

    @SuppressLint("StaticFieldLeak") // Holds the application context only, see detach().
    private static Browser instance;

    static Browser get(Context context) {
        if (instance == null) instance = new Browser(context.getApplicationContext());
        return instance;
    }

    final List<Tab> tabs = new ArrayList<>();
    final List<Web.Bookmark> bookmarks;
    final MediaSession session;
    int current;

    private final Context app;
    private final Map<String, Bitmap> icons = new HashMap<>();
    private final Set<String> fetched = new HashSet<>();
    private final MutableContextWrapper webContext;
    private final SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Ui ui;
    /** The phone's remote control while a car is connected. It never holds a page. */
    private Ui remote;
    private Tab mediaTab;
    private boolean playing;
    private boolean serviceRunning;
    private boolean screenOn;
    private boolean polling;
    private WebChromeClient.CustomViewCallback fullscreenCallback;
    /** Holds the playing page while no screen is showing it, see park(). */
    private Presentation parked;
    private VirtualDisplay parkedDisplay;
    private ImageReader parkedFrames;
    /** The playing video's picture for the media card, and where it came from. */
    private String artUrl = "";
    private Bitmap art;
    /** What the media card was last posted with. */
    private String shownCard = "";

    private boolean hasMedia;
    private int heldDirection;
    private int heldSteps;
    private int lastDirection;
    private long lastPress;
    private final Runnable holdSeek = new Runnable() {
        @Override public void run() {
            jump(heldDirection * JUMP_SECONDS);
            // A release that never arrives must not seek for ever.
            if (++heldSteps < 150) handler.postDelayed(this, REPEAT_MS);
        }
    };

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            probeTabs();
            if (screenOn || serviceRunning) handler.postDelayed(this, 1000);
            else polling = false;
        }
    };

    private Browser(Context app) {
        this.app = app;
        webContext = new MutableContextWrapper(app);
        prefs = app.getSharedPreferences("browser", Context.MODE_PRIVATE);
        bookmarks = Web.decode(prefs.getString("bookmarks", DEFAULT_BOOKMARKS));
        // Blank tabs, many of them left by pop-ups, are not brought back.
        String saved = prefs.getString("tabs", "");
        for (String url : Web.savedPages(saved)) {
            if (tabs.size() >= MAX_TABS) break;
            Tab tab = new Tab();
            tab.url = url;
            tabs.add(tab);
        }
        if (tabs.isEmpty()) tabs.add(new Tab());
        current = Math.max(0, Math.min(Web.savedCurrent(saved, prefs.getInt("current", 0)),
                tabs.size() - 1));

        session = new MediaSession(app, "CarMedia");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() {
                if (videoMode()) run(PLAY);
                else pressEnter();
            }
            @Override public void onPause() {
                if (videoMode()) run(PAUSE);
                else pressEnter();
            }
            @Override public void onStop() { stopPlayback(); }
            @Override public void onSkipToNext() { step(1); }
            @Override public void onSkipToPrevious() { step(-1); }
            @Override public void onFastForward() { step(1); }
            @Override public void onRewind() { step(-1); }
            @Override public boolean onMediaButtonEvent(Intent intent) {
                KeyEvent key = intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent.class);
                return key != null && mediaKey(key) || super.onMediaButtonEvent(intent);
            }
            @Override public void onSeekTo(long ms) {
                run("if(window.__carMedia)window.__carMedia.currentTime=" + ms / 1000.0);
            }
        });
    }

    void attach(Context activity, Ui screen) {
        webContext.setBaseContext(activity);
        ui = screen;
        screenOn = true;
        unpark();
        startPolling();
        if (remote != null) remote.onBrowserChanged();
    }

    void watch(Ui phone) {
        remote = phone;
    }

    void unwatch(Ui phone) {
        if (remote == phone) remote = null;
    }

    void setScreenOn(boolean on) {
        screenOn = on;
        if (on) {
            unpark();
            startPolling();
        } else {
            save();
        }
        claimButtons();
    }

    /**
     * Asks for the steering wheel's buttons while the car shows a page with nothing to play.
     * An app that is already playing sound keeps them.
     */
    private void claimButtons() {
        if (mediaTab != null) return;
        if (isOnCarScreen()) publish(false, 0);
        else session.setActive(false);
    }

    /** Called when the screen is destroyed. Web pages stay loaded. */
    void detach(Ui screen) {
        if (ui != screen) return;
        if (isFullscreen() && playing) handler.postDelayed(() -> run(PLAY), 500);
        exitFullscreen();
        for (Tab tab : tabs) {
            if (parked == null || tab != mediaTab) removeFromParent(tab.web);
        }
        ui = null;
        screenOn = false;
        webContext.setBaseContext(app);
        save();
    }

    /**
     * A page with no window is treated as hidden: sites pause it and the car's play button
     * does nothing. So when the screen goes away, the media page moves to a window on a
     * private display that nobody can see, and carries on as sound.
     */
    void park() {
        if (parked != null || mediaTab == null || mediaTab.web == null) return;
        boolean wasPlaying = playing;
        exitFullscreen();
        WebView web = mediaTab.web;
        int width = Math.max(web.getWidth(), 640);
        int height = Math.max(web.getHeight(), 360);
        parkedFrames = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
        // Frames are thrown away; they only have to be taken so that the page keeps drawing.
        parkedFrames.setOnImageAvailableListener(reader -> {
            try (Image frame = reader.acquireLatestImage()) {
                // Nothing to do with it.
            }
        }, handler);
        parkedDisplay = app.getSystemService(DisplayManager.class).createVirtualDisplay(
                "AAExplorer sound", width, height, mediaTab.dpi, parkedFrames.getSurface(),
                DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
                        | DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION);
        parked = new Presentation(app, parkedDisplay.getDisplay());
        removeFromParent(web);
        parked.setContentView(web);
        parked.show();
        if (wasPlaying) handler.postDelayed(() -> run(PLAY), 500);
    }

    private void unpark() {
        if (parked == null) return;
        if (mediaTab != null) removeFromParent(mediaTab.web);
        parked.dismiss();
        parked = null;
        parkedDisplay.release();
        parkedFrames.close();
        if (playing) handler.postDelayed(() -> run(PLAY), 500);
    }

    Tab tab() {
        return tabs.get(current);
    }

    /** The current tab's page, loading it the first time it is shown. */
    WebView show() {
        Tab tab = tab();
        // A page made for one screen draws at the wrong scale on another, so make it again.
        Bundle history = null;
        if (tab.web != null && tab.dpi != dpi()) {
            history = new Bundle();
            tab.web.saveState(history);
            exitFullscreen();
            removeFromParent(tab.web);
            tab.web.destroy();
            tab.web = null;
        }
        if (tab.web == null) {
            tab.web = newWebView(tab);
            boolean restored = history != null && tab.web.restoreState(history) != null;
            if (!restored && !tab.url.isEmpty()) load(tab.web, tab.url);
        }
        return tab.web;
    }

    /** Whether sites are asked for the pages they give a computer, as they are unless changed. */
    private boolean desktop() {
        return app.getSharedPreferences("ui", Context.MODE_PRIVATE).getInt("agent", 0) == 0;
    }

    private void load(WebView web, String url) {
        web.loadUrl(desktop() ? Web.desktopAddress(url) : url);
    }

    private int dpi() {
        return webContext.getResources().getDisplayMetrics().densityDpi;
    }

    /** Lays the current page out for a view this many pixels wide. */
    void fit(int viewWidth) {
        Tab tab = tab();
        if (tab.web == null || viewWidth <= 0) return;
        float density = tab.web.getResources().getDisplayMetrics().density;
        float scale = app.getSharedPreferences("ui", Context.MODE_PRIVATE)
                .getInt("scale", Web.DEFAULT_SCALE) / 100f;
        tab.fit = Web.fitScript(Math.round(viewWidth / density / scale), scale);
        tab.web.evaluateJavascript(tab.fit, null);
    }

    void clearCache() {
        // One call empties the cache shared by every page.
        for (Tab tab : tabs) {
            if (tab.web != null) {
                tab.web.clearCache(true);
                return;
            }
        }
        WebView spare = new WebView(app);
        spare.clearCache(true);
        spare.destroy();
    }

    /** A page picked on the phone must not load behind whatever the car has open. */
    private void bringPageForward() {
        if (remote != null && ui != null) ui.onShared();
    }

    void open(String url) {
        if (url.isEmpty()) return;
        bringPageForward();
        tab().url = url;
        tab().title = "";
        tab().icon = null;
        // With no screen to show it on, a new page waits until there is one.
        if (tab().web != null) load(tab().web, url);
        else if (ui != null) show();
        changed();
    }

    /**
     * Opens a page sent from another app, in a tab of its own unless the current one is blank
     * or there is no room. With no screen attached the page waits, so it cannot play unseen.
     */
    void openShared(String url) {
        run(PAUSE);
        exitFullscreen();
        if (!tab().url.isEmpty()) newTab();
        Tab tab = tab();
        tab.url = url;
        tab.title = "";
        tab.icon = null;
        if (tab.web != null) load(tab.web, url);
        if (ui != null) ui.onShared();
        if (remote != null) remote.onShared();
        changed();
    }

    /** Whether the browser is in view on a screen other than the phone's own. */
    boolean isOnCarScreen() {
        return ui != null && screenOn
                && webContext.getBaseContext().getDisplay().getDisplayId()
                != Display.DEFAULT_DISPLAY;
    }

    /** Turns the open tab back into a blank one, which shows the home page. Its page is gone. */
    void goHome() {
        Tab tab = tab();
        exitFullscreen();
        if (tab == mediaTab) stopPlayback();
        if (tab.web != null) {
            removeFromParent(tab.web);
            tab.web.destroy();
            tab.web = null;
        }
        tab.url = "";
        tab.title = "";
        tab.icon = null;
        tab.progress = 100;
        changed();
    }

    boolean newTab() {
        if (tabs.size() >= MAX_TABS) return false;
        tabs.add(new Tab());
        current = tabs.size() - 1;
        changed();
        return true;
    }

    void select(int index) {
        bringPageForward();
        current = index;
        changed();
    }

    void close(int index) {
        Tab tab = tabs.remove(index);
        if (tab == mediaTab) stopPlayback();
        if (tab.web != null) {
            removeFromParent(tab.web);
            tab.web.destroy();
        }
        if (tabs.isEmpty()) tabs.add(new Tab());
        if (current > index || current >= tabs.size()) current--;
        current = Math.max(0, current);
        changed();
    }

    boolean isBookmarked(String url) {
        for (Web.Bookmark b : bookmarks) if (b.url.equals(url)) return true;
        return false;
    }

    /** Adds a bookmark, or replaces the one being edited. */
    void saveBookmark(Web.Bookmark existing, String title, String url) {
        if (url.isEmpty()) return;
        Web.Bookmark saved = new Web.Bookmark(title.trim(), url);
        int index = existing == null ? -1 : bookmarks.indexOf(existing);
        if (index < 0) bookmarks.add(saved);
        else bookmarks.set(index, saved);
        changed();
    }

    /** The site's icon if it has been seen or fetched, otherwise null and a fetch starts. */
    Bitmap iconFor(String url) {
        String host = url.isEmpty() ? null : Uri.parse(url).getHost();
        if (host == null) return null;
        Bitmap icon = icons.get(host);
        if (icon != null) return icon;
        File file = iconFile(host);
        if (file.exists()) {
            icon = BitmapFactory.decodeFile(file.getPath());
            if (icon != null) icons.put(host, icon);
        } else if (url.startsWith("https://") && fetched.add(host)) {
            fetchIcon(host);
        }
        return icon;
    }

    private File iconFile(String host) {
        return new File(app.getFilesDir(), "icon-" + host.replaceAll("[^A-Za-z0-9.-]", "_"));
    }

    private void keepIcon(String url, Bitmap icon) {
        String host = url.isEmpty() ? null : Uri.parse(url).getHost();
        if (host == null) return;
        icons.put(host, icon);
        try (FileOutputStream out = new FileOutputStream(iconFile(host))) {
            icon.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (IOException ignored) {
            // The icon is only decoration; it will be asked for again.
        }
    }

    /** Asks the site itself for its icon, so no other service learns the bookmarks. */
    private void fetchIcon(String host) {
        new Thread(() -> {
            try {
                HttpURLConnection link = (HttpURLConnection)
                        new URL("https://" + host + "/favicon.ico").openConnection();
                link.setConnectTimeout(5000);
                link.setReadTimeout(5000);
                try (InputStream in = link.getInputStream()) {
                    Bitmap icon = BitmapFactory.decodeStream(in);
                    if (icon != null) {
                        handler.post(() -> {
                            keepIcon("https://" + host, icon);
                            notifyScreens();
                        });
                    }
                } finally {
                    link.disconnect();
                }
            } catch (IOException ignored) {
                // No icon: a letter is shown instead.
            }
        }).start();
    }

    void toggleBookmark() {
        String url = tab().url;
        if (url.isEmpty()) return;
        boolean removed = bookmarks.removeIf(b -> b.url.equals(url));
        if (!removed) bookmarks.add(new Web.Bookmark(tab().label(), url));
        changed();
    }

    void removeBookmark(Web.Bookmark bookmark) {
        bookmarks.remove(bookmark);
        changed();
    }

    boolean isFullscreen() {
        return fullscreenCallback != null;
    }

    void exitFullscreen() {
        if (fullscreenCallback == null) return;
        WebChromeClient.CustomViewCallback callback = fullscreenCallback;
        fullscreenCallback = null;
        if (ui != null) ui.onExitFullscreen();
        callback.onCustomViewHidden();
    }

    /**
     * Throws away every loaded page, so each is built again to fit the screen as it is now.
     * Tabs, bookmarks and cookies stay. The screens must be rebuilt afterwards.
     */
    void restart() {
        exitFullscreen();
        stopPlayback();
        for (Tab tab : tabs) {
            if (tab.web == null) continue;
            removeFromParent(tab.web);
            tab.web.destroy();
            tab.web = null;
            tab.progress = 100;
        }
    }

    void stopPlayback() {
        run(PAUSE);
        unpark();
        mediaTab = null;
        playing = false;
        hasMedia = false;
        handler.removeCallbacks(holdSeek);
        session.setActive(false);
        PlaybackService.stop();
        serviceRunning = false;
    }

    void serviceStopped() {
        serviceRunning = false;
    }

    private void run(String script) {
        if (mediaTab != null && mediaTab.web != null) {
            mediaTab.web.evaluateJavascript(script, null);
        }
    }

    /** Video buttons apply to a sound playing anywhere, full screen, or a video left paused. */
    private boolean videoMode() {
        return playing || isFullscreen()
                || hasMedia && (parked != null || mediaTab == tab());
    }

    /**
     * The steering wheel's buttons. On a video, previous and next seek, keep seeking while
     * held, and change track when pressed twice; otherwise they go back and forward, and play/pause presses Enter.
     */
    boolean mediaKey(KeyEvent event) {
        int direction;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_MEDIA_NEXT:
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                direction = 1;
                break;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                direction = -1;
                break;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_HEADSETHOOK:
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    if (!videoMode()) pressEnter();
                    else run(playing ? PAUSE : PLAY);
                }
                return true;
            default:
                return false;
        }
        if (event.getAction() == KeyEvent.ACTION_UP) {
            handler.removeCallbacks(holdSeek);
        } else if (event.getRepeatCount() == 0) {
            handler.removeCallbacks(holdSeek);
            if (step(direction)) {
                heldDirection = direction;
                heldSteps = 0;
                handler.postDelayed(holdSeek, HOLD_MS);
            }
        }
        return true;
    }

    /** One press of previous or next. True when it seeked, so holding on may seek further. */
    private boolean step(int direction) {
        if (videoMode()) {
            long now = SystemClock.uptimeMillis();
            boolean twice = direction == lastDirection && now - lastPress <= DOUBLE_MS;
            lastDirection = twice ? 0 : direction;
            lastPress = now;
            // The first press has already seeked: waiting for a second would slow every seek.
            if (twice) run(Web.trackScript(direction, JUMP_SECONDS));
            else jump(direction * JUMP_SECONDS);
            return !twice;
        }
        WebView web = tab().web;
        if (web != null) {
            if (direction > 0) web.goForward();
            else web.goBack();
        }
        return false;
    }

    private void pressEnter() {
        WebView web = tab().web;
        if (web == null) return;
        web.requestFocus();
        web.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
        web.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
    }

    private void jump(int seconds) {
        run("(function(){var e=window.__carMedia;if(!e)return;"
                + "var t=Math.max(0,e.currentTime+(" + seconds + "));"
                + "e.currentTime=isFinite(e.duration)?Math.min(t,e.duration):t;})()");
    }

    private void changed() {
        save();
        notifyScreens();
    }

    private void notifyScreens() {
        if (ui != null) ui.onBrowserChanged();
        if (remote != null) remote.onBrowserChanged();
    }

    private void save() {
        StringBuilder urls = new StringBuilder();
        for (Tab tab : tabs) {
            urls.append(tab.url.isEmpty() ? "-" : tab.url).append('\n');
        }
        prefs.edit()
                .putString("tabs", urls.toString())
                .putInt("current", current)
                .putString("bookmarks", Web.encode(bookmarks))
                .apply();
    }

    private void startPolling() {
        if (polling) return;
        polling = true;
        handler.post(poll);
    }

    private void probeTabs() {
        for (Tab tab : tabs) {
            if (tab.web == null) continue;
            tab.web.evaluateJavascript(PROBE, result -> onProbe(tab, result));
        }
    }

    private void onProbe(Tab tab, String result) {
        if (!tabs.contains(tab)) return;
        JSONObject media = null;
        try {
            if (result != null && result.startsWith("{")) media = new JSONObject(result);
        } catch (JSONException ignored) {
            // A page that returns nonsense has no media.
        }
        boolean on = media != null && media.optBoolean("playing");
        // Another tab only takes over the media card when it starts making sound.
        if (tab != mediaTab) {
            if (!on) return;
            mediaTab = tab;
        }
        hasMedia = media != null;
        if (media == null) {
            if (playing) publish(false, 0);
            playing = false;
            return;
        }
        playing = on;
        loadArt(media.optString("art"));
        MediaMetadata.Builder details = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, media.optString("title"))
                .putString(MediaMetadata.METADATA_KEY_ARTIST, media.optString("artist"))
                .putLong(MediaMetadata.METADATA_KEY_DURATION,
                        (long) (media.optDouble("duration", 0) * 1000));
        if (art != null) details.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art);
        session.setMetadata(details.build());
        String card = media.optString("title") + '\n' + (art == null ? "" : artUrl);
        if (!card.equals(shownCard)) {
            shownCard = card;
            PlaybackService.refresh();
        }
        publish(on, (long) (media.optDouble("position", 0) * 1000));
        if (on && !serviceRunning) startService();
    }

    /** Fetches the video's picture once; the next look at the page puts it on the card. */
    private void loadArt(String url) {
        if (url.equals(artUrl)) return;
        artUrl = url;
        art = null;
        if (!url.startsWith("http")) return;
        new Thread(() -> {
            try {
                HttpURLConnection link = (HttpURLConnection) new URL(url).openConnection();
                link.setConnectTimeout(5000);
                link.setReadTimeout(5000);
                try (InputStream in = link.getInputStream()) {
                    Bitmap picture = BitmapFactory.decodeStream(in);
                    handler.post(() -> {
                        if (picture != null && url.equals(artUrl)) art = shrink(picture);
                    });
                } finally {
                    link.disconnect();
                }
            } catch (IOException ignored) {
                // The card goes without a picture.
            }
        }).start();
    }

    /** Media cards pass pictures between processes, which large ones do not survive. */
    private static Bitmap shrink(Bitmap picture) {
        int longest = Math.max(picture.getWidth(), picture.getHeight());
        if (longest <= 512) return picture;
        return Bitmap.createScaledBitmap(picture, picture.getWidth() * 512 / longest,
                picture.getHeight() * 512 / longest, true);
    }

    private void publish(boolean on, long positionMs) {
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                        | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_STOP
                        | PlaybackState.ACTION_SEEK_TO
                        | PlaybackState.ACTION_SKIP_TO_NEXT
                        | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                        | PlaybackState.ACTION_FAST_FORWARD
                        | PlaybackState.ACTION_REWIND)
                .setState(on ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                        positionMs, on ? 1f : 0f)
                .build());
        session.setActive(true);
    }

    private void startService() {
        try {
            app.startForegroundService(new Intent(app, PlaybackService.class));
            serviceRunning = true;
        } catch (IllegalStateException e) {
            // Android refuses this from the background; the next visible playback retries.
            serviceRunning = false;
        }
    }

    private static void removeFromParent(View view) {
        if (view != null && view.getParent() != null) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
    }

    /** Pages pause video when told they are hidden, so a playing page is never told. */
    private final class TabWebView extends WebView {
        private final Tab tab;

        TabWebView(Context context, Tab tab) {
            super(context);
            this.tab = tab;
        }

        @Override protected void onWindowVisibilityChanged(int visibility) {
            super.onWindowVisibilityChanged(
                    playing && tab == mediaTab ? View.VISIBLE : visibility);
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private WebView newWebView(Tab tab) {
        WebView web = new TabWebView(webContext, tab);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSupportMultipleWindows(true);
        // Honour the page's viewport, as Chrome on a phone does: responsive pages start at 1x.
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        if (desktop()) {
            s.setUserAgentString(Web.desktopAgent(WebSettings.getDefaultUserAgent(app)));
        }
        tab.dpi = dpi();
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                // Ignore intent:// and market:// links that try to jump to another app.
                String scheme = r.getUrl().getScheme();
                return !"https".equals(scheme) && !"http".equals(scheme);
            }

            @Override public void onPageCommitVisible(WebView v, String url) {
                refit(v);
            }

            @Override public void onPageFinished(WebView v, String url) {
                refit(v);
            }

            private void refit(WebView v) {
                if (tab.fit != null) v.evaluateJavascript(tab.fit, null);
            }

            @Override public void onPageStarted(WebView v, String url, Bitmap favicon) {
                update(v, url);
            }

            @Override public void doUpdateVisitedHistory(WebView v, String url, boolean reload) {
                update(v, url);
            }

            private void update(WebView v, String url) {
                if (!url.startsWith("http") || url.equals(tab.url)) return;
                tab.url = url;
                tab.title = "";
                changed();
            }
        });
        web.setWebChromeClient(new Chrome(tab));
        return web;
    }

    private final class Chrome extends WebChromeClient {
        private final Tab tab;

        Chrome(Tab tab) {
            this.tab = tab;
        }

        @Override public void onReceivedTitle(WebView v, String title) {
            tab.title = title == null || title.startsWith("http") ? "" : title;
            changed();
        }

        @Override public void onReceivedIcon(WebView v, Bitmap icon) {
            tab.icon = icon;
            keepIcon(tab.url, icon);
            changed();
        }

        @Override public void onProgressChanged(WebView v, int progress) {
            tab.progress = progress;
            if (ui != null) ui.onProgress();
            if (remote != null) remote.onProgress();
        }

        @Override public void onShowCustomView(View view, CustomViewCallback callback) {
            if (ui == null || fullscreenCallback != null) {
                callback.onCustomViewHidden();
                return;
            }
            fullscreenCallback = callback;
            ui.onEnterFullscreen(view);
        }

        @Override public void onHideCustomView() {
            exitFullscreen();
        }

        /** Links that ask for a new window open in a new tab, like Chrome. */
        @Override public boolean onCreateWindow(WebView v, boolean dialog, boolean userGesture,
                Message result) {
            if (!userGesture || !newTab()) return false;
            ((WebView.WebViewTransport) result.obj).setWebView(show());
            result.sendToTarget();
            return true;
        }

        @Override public void onPermissionRequest(PermissionRequest request) {
            // Protected playback (DRM) only; never camera or microphone.
            for (String resource : request.getResources()) {
                if (PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID.equals(resource)
                        && "https".equals(request.getOrigin().getScheme())) {
                    request.grant(new String[] {resource});
                    return;
                }
            }
            request.deny();
        }
    }
}
