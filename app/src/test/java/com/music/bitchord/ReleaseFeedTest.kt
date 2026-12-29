package com.music.bitchord

import com.music.bitchord.data.ReleaseFeed
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.*
import org.junit.Test

class ReleaseFeedTest {
    private val fixture = checkNotNull(javaClass.getResourceAsStream("/akmusic-release-1.12.json"))
        .bufferedReader().use { it.readText() }

    private fun parse(raw: String = fixture, abi: String = "arm64-v8a") =
        ReleaseFeed.parse(Json.parseToJsonElement(raw).jsonArray, listOf(abi), "AKMUSIC-")

    private fun release(version: String) = fixture.replace("1.12", version)

    @Test fun liveAssetNamesAndChecksums() {
        val arm = parse().single()
        assertEquals("1.12", arm.version)
        assertEquals(92151677L, arm.apkSize)
        assertEquals("19a1e4b7140183ec51e92e366e1718d86405baa86804c5cd7227dbe60c9f602f", arm.apkSha256)
        assertTrue(arm.apkUrl!!.endsWith("-arm64-v8a.apk"))
        assertTrue(parse(abi = "x86_64").single().apkUrl!!.endsWith("-universal.apk"))
        assertNull(ReleaseFeed.upgrade(listOf(arm), "1.12"))
        assertNull(ReleaseFeed.upgrade(listOf(arm), "1.12.1"))
        assertEquals(arm, ReleaseFeed.upgrade(listOf(arm), "1.9"))
    }

    @Test fun choosesHighestStablePatchOrMajorEvenWhenReleasesAreReordered() {
        val entries = listOf("1.12.2", "2.0", "1.13", "1.12.10").map { parse(release(it)).single() }
        assertEquals("2.0", ReleaseFeed.upgrade(entries, "1.12.1")?.version)
        assertEquals("1.12.10", ReleaseFeed.upgrade(listOf(entries.first(), entries.last()), "1.12.1")?.version)
        assertNull(ReleaseFeed.upgrade(entries, "2.0.0"))
    }

    @Test fun doesNotOfferDraftBetaForeignOrUnverifiedBuilds() {
        assertTrue(parse(fixture.replace("\"draft\": false", "\"draft\": true")).isEmpty())
        assertTrue(parse(fixture.replace("\"prerelease\": false", "\"prerelease\": true")).isEmpty())
        assertTrue(parse(release("2.0-beta")).isEmpty())
        assertNull(parse(fixture.replace("github.com", "example.org")).single().apkUrl)
        assertNull(ReleaseFeed.upgrade(parse(fixture.replace("sha256:", "missing:")), "1.11"))
        assertNull(parse(fixture.replace("-universal.apk", "-x86_64.apk"), "armeabi-v7a").single().apkUrl)
    }

    @Test fun otaNotesAreDatedReadOnceAndNeverReplacePendingApks() {
        val notice = Json.parseToJsonElement("""{
            "tag_name":"ota-2026.12.30.1", "name":"Party service", "body":"Reconnect changes",
            "published_at":"2026-12-30T09:00:00Z","prerelease":true, "assets":[]
        }""")
        val list = JsonArray(Json.parseToJsonElement(fixture).jsonArray + notice)
        val entries = ReleaseFeed.parse(list, listOf("arm64-v8a"), "AKMUSIC-")
        val state = ReleaseFeed.State(entries)
        val ota = state.unread!!
        assertTrue(ota.isOta)
        assertEquals("Reconnect changes", ota.notes)
        assertTrue(ota.publishedAt > entries.last().publishedAt)
        assertNull(ota.apkUrl)
        assertEquals("1.12", ReleaseFeed.upgrade(entries, "1.11")?.version)
        val read = state.copy(read = setOf(ota.tag))
        assertNull(read.unread)
        assertEquals("v1.12", read.copy(upgradedTo = "1.12").unread?.tag)
        assertNull(read.copy(upgradedTo = "1.12", read = read.read + "v1.12").unread)
    }
}
