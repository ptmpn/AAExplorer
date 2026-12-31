package com.example.carmedia;

import static org.junit.Assert.assertEquals;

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
}
