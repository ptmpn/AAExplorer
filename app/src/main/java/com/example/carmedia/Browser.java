package com.example.carmedia;

import android.annotation.SuppressLint;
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
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.view.Display;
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
        boolean desktop;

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
            + "return {playing:!!on,title:(md&&md.title)||document.title,"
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
    private Tab mediaTab;
    private boolean playing;
    private boolean serviceRunning;
    private boolean screenOn;
    private boolean polling;
    private WebChromeClient.CustomViewCallback fullscreenCallback;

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
        for (String url : prefs.getString("tabs", "").split("\n")) {
            if (!url.isEmpty() && tabs.size() < MAX_TABS) {
                Tab tab = new Tab();
                tab.url = url.startsWith("http") ? url : "";
                tabs.add(tab);
            }
        }
        String desktop = prefs.getString("desktop", "");
        for (int i = 0; i < Math.min(tabs.size(), desktop.length()); i++) {
            tabs.get(i).desktop = desktop.charAt(i) == '1';
        }
        if (tabs.isEmpty()) tabs.add(new Tab());
        current = Math.max(0, Math.min(prefs.getInt("current", 0), tabs.size() - 1));

        session = new MediaSession(app, "CarMedia");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { run(PLAY); }
            @Override public void onPause() { run(PAUSE); }
            @Override public void onStop() { stopPlayback(); }
            @Override public void onSkipToNext() { jump(JUMP_SECONDS); }
            @Override public void onSkipToPrevious() { jump(-JUMP_SECONDS); }
            @Override public void onSeekTo(long ms) {
                run("if(window.__carMedia)window.__carMedia.currentTime=" + ms / 1000.0);
            }
        });
    }

    void attach(Context activity, Ui screen) {
        webContext.setBaseContext(activity);
        ui = screen;
        screenOn = true;
        startPolling();
    }

    void setScreenOn(boolean on) {
        screenOn = on;
        if (on) startPolling();
        else save();
    }

    /** Called when the screen is destroyed. Web pages stay loaded. */
    void detach(Ui screen) {
        if (ui != screen) return;
        if (isFullscreen() && playing) handler.postDelayed(() -> run(PLAY), 500);
        exitFullscreen();
        for (Tab tab : tabs) removeFromParent(tab.web);
        ui = null;
        screenOn = false;
        webContext.setBaseContext(app);
        save();
    }

    Tab tab() {
        return tabs.get(current);
    }

    /** The current tab's page, loading it the first time it is shown. */
    WebView show() {
        Tab tab = tab();
        if (tab.web == null) {
            tab.web = newWebView(tab);
            if (!tab.url.isEmpty()) tab.web.loadUrl(tab.url);
        }
        return tab.web;
    }

    void open(String url) {
        if (url.isEmpty()) return;
        tab().url = url;
        tab().title = "";
        tab().icon = null;
        show().loadUrl(url);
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
        if (tab.web != null) tab.web.loadUrl(url);
        if (ui != null) ui.onShared();
        changed();
    }

    /** Whether the browser is in view on a screen other than the phone's own. */
    boolean isOnCarScreen() {
        return ui != null && screenOn
                && webContext.getBaseContext().getDisplay().getDisplayId()
                != Display.DEFAULT_DISPLAY;
    }

    void setDesktop(boolean on) {
        Tab tab = tab();
        tab.desktop = on;
        if (tab.web != null) {
            applyDesktop(tab.web, on);
            if (!tab.url.isEmpty()) {
                tab.web.loadUrl(on ? Web.desktopAddress(tab.url) : tab.url);
            }
        }
        changed();
    }

    private void applyDesktop(WebView web, boolean on) {
        WebSettings s = web.getSettings();
        // A null user agent puts the WebView's own back.
        s.setUserAgentString(on
                ? Web.desktopAgent(WebSettings.getDefaultUserAgent(app)) : null);
        s.setUseWideViewPort(on);
        s.setLoadWithOverviewMode(on);
    }

    boolean newTab() {
        if (tabs.size() >= MAX_TABS) return false;
        tabs.add(new Tab());
        current = tabs.size() - 1;
        changed();
        return true;
    }

    void select(int index) {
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
                            if (ui != null) ui.onBrowserChanged();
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

    void stopPlayback() {
        run(PAUSE);
        mediaTab = null;
        playing = false;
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

    private void jump(int seconds) {
        run("(function(){var e=window.__carMedia;if(!e)return;"
                + "var t=Math.max(0,e.currentTime+(" + seconds + "));"
                + "e.currentTime=isFinite(e.duration)?Math.min(t,e.duration):t;})()");
    }

    private void changed() {
        save();
        if (ui != null) ui.onBrowserChanged();
    }

    private void save() {
        StringBuilder urls = new StringBuilder();
        StringBuilder desktop = new StringBuilder();
        for (Tab tab : tabs) {
            urls.append(tab.url.isEmpty() ? "-" : tab.url).append('\n');
            desktop.append(tab.desktop ? '1' : '0');
        }
        prefs.edit()
                .putString("tabs", urls.toString())
                .putString("desktop", desktop.toString())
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
        if (media == null) {
            if (playing) publish(false, 0);
            playing = false;
            return;
        }
        playing = on;
        session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, media.optString("title"))
                .putString(MediaMetadata.METADATA_KEY_ARTIST, media.optString("artist"))
                .putLong(MediaMetadata.METADATA_KEY_DURATION,
                        (long) (media.optDouble("duration", 0) * 1000))
                .build());
        publish(on, (long) (media.optDouble("position", 0) * 1000));
        if (on && !serviceRunning) startService();
    }

    private void publish(boolean on, long positionMs) {
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                        | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_STOP
                        | PlaybackState.ACTION_SEEK_TO
                        | PlaybackState.ACTION_SKIP_TO_NEXT
                        | PlaybackState.ACTION_SKIP_TO_PREVIOUS)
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
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                // Ignore intent:// and market:// links that try to jump to another app.
                String scheme = r.getUrl().getScheme();
                return !"https".equals(scheme) && !"http".equals(scheme);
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
        if (tab.desktop) applyDesktop(web, true);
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
