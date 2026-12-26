package com.kursbul.core.search

import org.junit.Assert.assertEquals
import org.junit.Test

class SocialHandleTest {
    @Test
    fun theAccountNameIsShownForAProfileAddress() {
        assertEquals("@modaspor", SocialHandle.of("instagram", "https://www.instagram.com/modaspor/"))
        assertEquals("@modaspor", SocialHandle.of("tiktok", "https://tiktok.com/@modaspor"))
        assertEquals("@modaspor", SocialHandle.of("youtube", "https://youtube.com/@modaspor/videos"))
        assertEquals("moda-spor", SocialHandle.of("linkedin", "https://linkedin.com/company/moda-spor"))
        assertEquals("modaspor", SocialHandle.of("facebook", "https://facebook.com/modaspor"))
    }

    @Test
    fun anotherShapeShowsAShortAddress() {
        assertEquals("youtube.com/channel/abc", SocialHandle.of("youtube", "https://www.youtube.com/channel/abc"))
        assertEquals("ornek.org", SocialHandle.of("other", "https://ornek.org"))
        assertEquals("not an address", SocialHandle.of("other", "not an address"))
    }
}
