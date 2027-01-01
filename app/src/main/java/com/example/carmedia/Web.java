package com.example.carmedia;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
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

    /** One bookmark per line: address, tab, title. */
    static String encode(List<Bookmark> bookmarks) {
        StringBuilder out = new StringBuilder();
        for (Bookmark b : bookmarks) {
            out.append(clean(b.url)).append('\t').append(clean(b.title)).append('\n');
        }
        return out.toString();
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
