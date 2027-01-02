package com.example.carmedia;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class WebTest {
    @Test public void addressesGetHttps() {
        assertEquals("https://monomax.me", Web.toUrl(" monomax.me "));
        assertEquals("https://m.youtube.com/watch?v=a", Web.toUrl("m.youtube.com/watch?v=a"));
        assertEquals("http://example.com", Web.toUrl("http://example.com"));
    }

    @Test public void everythingElseIsSearched() {
        assertEquals("https://www.google.com/search?q=thai+movies", Web.toUrl("thai movies"));
        assertEquals("https://www.google.com/search?q=weather", Web.toUrl("weather"));
        assertEquals("", Web.toUrl("   "));
    }

    @Test public void bookmarksSurviveSaving() {
        List<Web.Bookmark> saved = Web.decode(Web.encode(Arrays.asList(
                new Web.Bookmark("A\tB\nC", "https://a.example/"),
                new Web.Bookmark("", "https://b.example/"))));
        assertEquals(2, saved.size());
        assertEquals("A B C", saved.get(0).title);
        assertEquals("https://b.example/", saved.get(1).url);
        assertEquals(0, Web.decode("").size());
    }

    @Test public void blankTabsAreNotBroughtBack() {
        String saved = "-\nhttps://a.example/\n-\nhttps://b.example/\n-\n";
        assertEquals(Arrays.asList("https://a.example/", "https://b.example/"),
                Web.savedPages(saved));
        assertEquals(0, Web.savedCurrent(saved, 0));
        assertEquals(0, Web.savedCurrent(saved, 2));
        assertEquals(1, Web.savedCurrent(saved, 3));
        assertEquals(1, Web.savedCurrent(saved, 4));
        assertEquals(0, Web.savedPages("-\n-\n").size());
    }

    @Test public void sharedTextOpensItsLink() {
        assertEquals("https://youtu.be/abc?t=5",
                Web.fromShare("A video title https://youtu.be/abc?t=5"));
        assertEquals("https://monomax.me/x", Web.fromShare("monomax.me/x"));
        assertEquals("", Web.fromShare("   "));
    }

    @Test public void desktopSiteAsksAsAComputer() {
        assertEquals("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) "
                        + "Chrome/140.0.0.0 Safari/537.36",
                Web.desktopAgent("Mozilla/5.0 (Linux; Android 16; Pixel; wv) AppleWebKit/537.36 "
                        + "(KHTML, like Gecko) Version/4.0 Chrome/140.0.0.0 Mobile Safari/537.36"));
        assertEquals("https://www.youtube.com/watch?v=a",
                Web.desktopAddress("https://m.youtube.com/watch?v=a"));
        assertEquals("https://m.example.com/", Web.desktopAddress("https://m.example.com/"));
    }

    @Test public void pagesAreLaidOutWideAndShownSmall() {
        assertEquals(100, Web.DEFAULT_SCALE);
        assertArrayEquals(new int[] {60, 80, 100, 120, 150, 200}, Web.PAGE_SCALES);
        assertEquals(Web.PAGE_SCALES.length, Web.PAGE_SCALE_NAMES.length);
        String script = Web.fitScript(2000, 0.6f);
        assertTrue(script.contains("width=2000, initial-scale=0.6000"));
        assertTrue(script.contains(".player-container.sticky-player{position:absolute!important}"));
    }
}
