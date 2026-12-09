package com.lucent.assistant.core.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class AppMatcherTest {

    private val youtube = LaunchableApp("YouTube", "com.google.android.youtube")
    private val camera = LaunchableApp("Camera", "com.android.camera")
    private val maps = LaunchableApp("Maps", "com.google.android.apps.maps")
    private val workChat = LaunchableApp("Chat", "com.example.workchat")
    private val homeChat = LaunchableApp("Chat", "com.example.homechat")

    @Test
    fun findsExactLabelIgnoringCaseAndPunctuation() {
        assertEquals(
            AppMatch.Found(youtube),
            matchApps(listOf(youtube, camera, maps), "youtube")
        )
        assertEquals(
            AppMatch.Found(youtube),
            matchApps(listOf(youtube, camera), "You-Tube!")
        )
    }

    @Test
    fun findsExactPackageName() {
        assertEquals(
            AppMatch.Found(maps),
            matchApps(listOf(youtube, maps), "com.google.android.apps.maps")
        )
    }

    @Test
    fun exactMatchWinsOverPrefixMatches() {
        val music = LaunchableApp("YouTube Music", "com.google.android.apps.youtube.music")
        assertEquals(
            AppMatch.Found(youtube),
            matchApps(listOf(youtube, music), "YouTube")
        )
    }

    @Test
    fun duplicateLabelsAreAmbiguousEvenWhenExact() {
        assertEquals(
            AppMatch.Ambiguous(listOf(homeChat, workChat)),
            matchApps(listOf(homeChat, workChat, camera), "Chat")
        )
    }

    @Test
    fun prefixMatchesCanBeDisambiguated() {
        val map = LaunchableApp("Maps", "com.example.maps")
        val mapsGo = LaunchableApp("Maps Go", "com.example.mapsgo")
        assertEquals(
            AppMatch.Ambiguous(listOf(map, mapsGo)),
            matchApps(listOf(map, mapsGo), "map")
        )
        assertEquals(
            AppMatch.Found(mapsGo),
            matchApps(listOf(map, mapsGo), "Maps Go")
        )
    }

    @Test
    fun substringMatchReturnsWhenUnique() {
        val clock = LaunchableApp("Clock", "com.android.deskclock")
        assertEquals(
            AppMatch.Found(clock),
            matchApps(listOf(youtube, clock), "lock")
        )
    }

    @Test
    fun missingAppIsNotFound() {
        assertEquals(AppMatch.NotFound, matchApps(listOf(youtube, camera), "Spotify"))
        assertEquals(AppMatch.NotFound, matchApps(listOf(youtube), "   "))
    }
}
