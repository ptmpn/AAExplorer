package com.example.carmedia;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Address bar rules and the bookmark list format. Plain Java so it can be unit tested. */
final class Web {
    static final class Bookmark {
        final String title;
        final String url;

        Bookmark(String title, String url) {
            this.title = title;
            this.url = url;
        }
    }

    private Web() { }

    /** Turns what was typed into a web address, or a Google search if it isn't one. */
    static String toUrl(String typed) {
        String text = typed.trim();
        if (text.isEmpty()) return "";
        if (text.startsWith("https://") || text.startsWith("http://")) return text;
        boolean address = text.indexOf(' ') < 0
                && text.matches("(?i)(localhost|([\\w-]+\\.)+[a-z]{2,})(:\\d+)?([/?#].*)?");
        if (address) return "https://" + text;
        try {
            return "https://www.google.com/search?q="
                    + URLEncoder.encode(text, StandardCharsets.UTF_8.name());
        } catch (java.io.UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }

    /** What another app shared: the first web address in it, else a search for the words. */
    static String fromShare(String shared) {
        Matcher link = Pattern.compile("(?i)https?://\\S+").matcher(shared);
        return link.find() ? link.group() : toUrl(shared);
    }

    /**
     * Page scale as a percentage, the default first. Lower lays the site out
     * wider and draws it smaller.
     */
    static final int DEFAULT_SCALE = 100;
    static final int[] PAGE_SCALES = {60, 80, DEFAULT_SCALE, 120, 150, 200};
    static final String[] PAGE_SCALE_NAMES = {"0.6", "0.8", "1", "1.2", "1.5", "2"};

    /**
     * Has the page lay itself out {@code width} CSS pixels wide and shown at {@code scale}. The
     * view itself is never scaled: a scaled WebView tells the site that less of it is visible than
     * really is, and bars pinned to the bottom then float above an empty strip.
     */
    static String fitScript(int width, float scale) {
        String s = String.format(Locale.US, "%.4f", scale);
        String content = "width=" + width + ", initial-scale=" + s
                + ", minimum-scale=" + s + ", maximum-scale=" + s;
        return "(function(c){var h=document.head||document.documentElement;if(!h)return;"
                + "var m=document.querySelector('meta[name=viewport]');"
                + "if(!m){m=document.createElement('meta');m.name='viewport';h.appendChild(m);}"
                + "if(m.getAttribute('content')!==c)m.setAttribute('content',c);})('" + content + "');"
                + YOUTUBE;
    }

    /**
     * YouTube's phone page pins a playing video to the top, and on a wide screen that video is
     * taller than the screen, leaving the rest nowhere to scroll. This lets it scroll away with
     * the page and keeps it no taller than what is visible. Full screen is left alone.
     */
    private static final String PAGE = "body:not([faux-fullscreen=\\\"true\\\"]) ";
    private static final String YOUTUBE = "(function(){"
            + "if(!/(^|\\.)youtube\\.com$/.test(location.hostname)||document.getElementById('aa-yt'))return;"
            + "var s=document.createElement('style');s.id='aa-yt';s.textContent=\""
            + PAGE + ".player-container.sticky-player{position:absolute!important}"
            + PAGE + ".player-container .player-size," + PAGE + "ytm-watch .player-size"
            + "{padding-bottom:min(56.25%,calc(100vh - 48px))!important}\";"
            + "(document.head||document.documentElement).appendChild(s);"
            + "dispatchEvent(new Event('resize'));})()";

    /**
     * Presses the page's own previous or next button. Without one, previous goes back a page on
     * YouTube, and anything else seeks again.
     */
    static String trackScript(int direction, int seconds) {
        String word = direction > 0 ? "next" : "previous";
        String find = ".ytp-" + (direction > 0 ? "next" : "prev") + "-button,"
                + "[aria-label^=\"" + word + " video\" i],[title^=\"" + word + " video\" i],"
                + "[aria-label^=\"" + word + " episode\" i],[title^=\"" + word + " episode\" i],"
                + "[aria-label^=\"" + word + " track\" i],[title^=\"" + word + " track\" i]";
        return "(function(){var all=document.querySelectorAll('" + find + "');"
                + "for(var i=0;i<all.length;i++){var b=all[i];"
                + "if(b.getClientRects().length&&!b.disabled"
                + "&&b.getAttribute('aria-disabled')!=='true'){b.click();return;}}"
                + (direction < 0 ? "if(/(^|\\.)youtube\\.com$/.test(location.hostname)"
                        + "&&location.pathname==='/watch'){history.back();return;}" : "")
                + "var e=window.__carMedia;if(!e)return;"
                + "var t=Math.max(0,e.currentTime+(" + direction * seconds + "));"
                + "e.currentTime=isFinite(e.duration)?Math.min(t,e.duration):t;})()";
    }

    /** One bookmark per line: address, tab, title. */
    static String encode(List<Bookmark> bookmarks) {
        StringBuilder out = new StringBuilder();
        for (Bookmark b : bookmarks) {
            out.append(clean(b.url)).append('\t').append(clean(b.title)).append('\n');
        }
        return out.toString();
    }

    /** The pages among the saved tabs, one address a line; blank tabs are left out. */
    static List<String> savedPages(String stored) {
        List<String> out = new ArrayList<>();
        for (String line : stored.split("\n")) if (line.startsWith("http")) out.add(line);
        return out;
    }

    /** Where the tab that was open lands among those pages: itself, else the one before it. */
    static int savedCurrent(String stored, int current) {
        String[] lines = stored.split("\n");
        int pages = 0;
        for (int i = 0; i <= current && i < lines.length; i++) {
            if (lines[i].startsWith("http")) pages++;
        }
        return Math.max(0, pages - 1);
    }

    /** The WebView's own user agent, reworded as the same browser on a desktop computer. */
    static String desktopAgent(String mobile) {
        return mobile.replaceFirst("\\(Linux; Android[^)]*\\)", "(X11; Linux x86_64)")
                .replace("Version/4.0 ", "")
                .replace(" Mobile", "");
    }

    /** YouTube's phone address stays a phone page whatever the browser says it is. */
    static String desktopAddress(String url) {
        return url.replaceFirst("^https://m\\.youtube\\.com", "https://www.youtube.com");
    }

    static List<Bookmark> decode(String stored) {
        List<Bookmark> out = new ArrayList<>();
        for (String line : stored.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab > 0) out.add(new Bookmark(line.substring(tab + 1), line.substring(0, tab)));
        }
        return out;
    }

    private static String clean(String value) {
        return value.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
    }
}
