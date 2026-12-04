package com.nikhil.yt.playback

import org.junit.Assert.*
import org.junit.Test

class AudioSponsorBlockTest {
    @Test fun matchingDurationAndCategoryAreRequired() {
        val segment = AudioSponsorSegment(1000, 5000, 20000)
        assertEquals(segment, audioSponsorTarget(listOf(segment), emptySet(), 20000, 2000))
        assertNull(audioSponsorTarget(listOf(segment), emptySet(), 30000, 2000))
        assertNull(audioSponsorTarget(listOf(segment), setOf(segment), 20000, 2000))
        assertNull(audioSponsorTarget(listOf(segment), emptySet(), 20000, 5000))
        assertNull(audioSponsorTarget(listOf(segment.copy(endMs = 19000)), emptySet(), 20000, 2000))
    }
    @Test fun onlyTheExactHashBucketItemAndSkipActionsAreUsed() {
        val body = """[{"videoID":"other","segments":[]},{"videoID":"abcdefghijk","segments":[
        {"segment":[1,5],"videoDuration":20,"category":"sponsor","actionType":"skip"},
        {"segment":[2,6],"videoDuration":20,"category":"sponsor","actionType":"mute"},
        {"segment":[2,6],"videoDuration":0,"category":"music_offtopic","actionType":"skip"}
        ]}]"""
        assertEquals(listOf(AudioSponsorSegment(1000, 5000, 20000)),
            parseAudioSponsorSegments(body, "abcdefghijk"))
        assertTrue(parseAudioSponsorSegments(body, "xxxxxxxxxxx").isEmpty())
        assertEquals(4, AudioSponsorBlock.hashPrefix("abcdefghijk").length)
        assertEquals("5f6b", AudioSponsorBlock.hashPrefix("dQw4w9WgXcQ"))
    }

    @Test fun requestUsesOfficialHashedPathAndOnlySkipCategories() {
        val url = AudioSponsorBlock.requestUrl("dQw4w9WgXcQ")
        assertEquals("https", url.scheme)
        assertEquals("sponsor.ajay.app", url.host)
        assertEquals("/api/skipSegments/5f6b", url.encodedPath)
        assertEquals(listOf("sponsor", "music_offtopic"), url.queryParameterValues("category"))
        assertEquals("skip", url.queryParameter("actionType"))
        assertEquals("YouTube", url.queryParameter("service"))
        assertFalse(url.toString().contains("dQw4w9WgXcQ"))
    }
    @Test fun introCorrectionRequiresMatchingLeadingNonMusicCutAndEarlyLyrics() {
        val cut = AudioSponsorSegment(0L, 10_000L, 210_000L, "music_offtopic")
        val intro = audioLyricsIntro("track", listOf(cut), 210_000L)
        assertNotNull(intro)
        assertEquals(10_000L, lyricsIntroDelayMs(intro, 2000L, 190_000L))
        assertEquals(0L, lyricsIntroDelayMs(intro, 12_000L, 195_000L))
        assertEquals(0L, lyricsIntroDelayMs(intro, 2000L, 207_000L))
        assertEquals(0L, lyricsIntroDelayMs(null, 2000L, 190_000L))
        assertNull(audioLyricsIntro("track", listOf(cut.copy(category = "sponsor")), 210_000L))
        assertNull(audioLyricsIntro("track", listOf(cut.copy(startMs = 5000L)), 210_000L))
        assertNull(audioLyricsIntro("track", listOf(cut), 200_000L))
    }
}
