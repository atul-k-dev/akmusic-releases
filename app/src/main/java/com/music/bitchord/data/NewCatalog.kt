package com.music.bitchord.data

import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.CanvasSource
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

// Display only. Matching, cache keys and external links keep the source metadata.
private const val SERVICE = """(?:\s*|\bApple\s+|\bAK\s*)Music\b"""
private val serviceName = Regex(SERVICE, RegexOption.IGNORE_CASE)
private val exclusiveShelf = Regex("""Only on $SERVICE""", RegexOption.IGNORE_CASE)
private val servicePossessive = Regex("""$SERVICE['’]s\b""", RegexOption.IGNORE_CASE)
private val serviceSuffix = Regex("""\s+(?:only\s+)?(?:on|by|from|at|for)\s+$SERVICE(?=[.!?,]|$)""", RegexOption.IGNORE_CASE)
private val extraSpace = Regex("""[ \t]{2,}""")

internal fun String.newPageLabel(): String {
    if (!contains("Music", ignoreCase = true) || !serviceName.containsMatchIn(this)) return this
    if (exclusiveShelf.matches(trim())) return "Exclusives"
    return replace(servicePossessive, "The")
        .replace(serviceSuffix, "")
        .replace(serviceName, "")
        .replace(extraSpace, " ")
        .trim { it.isWhitespace() || it in "·|:–—-" }
}

@Serializable
enum class NewLayout { FEATURE, COVERS, SONGS, EPISODES, VIDEOS, LINKS }

@Serializable
data class NewItem(
    val title: String,
    val credit: String = "",
    val url: String,
    val kind: String,
    val image: String? = null,
    val color: String? = null,
    val heading: String = "",
    val description: String = "",
    val cover: String? = null,
    val explicit: Boolean = false,
    val rank: String? = null,
    val duration: Int? = null,
    val album: String? = null,
    val tallHero: Boolean = false,
    val motionTall: String? = null,
    val motionSquare: String? = null,
) {
    fun motionArtwork(): CanvasArtwork? {
        val primary = motionTall ?: motionSquare ?: return null
        return CanvasArtwork(
            url = primary,
            fallbackUrl = motionSquare?.takeUnless { it == primary },
            source = CanvasSource.APPLE,
            portraitUrl = motionTall,
        )
    }
}

@Serializable
data class NewShelf(val title: String, val layout: NewLayout, val items: List<NewItem>, val room: String? = null, val rows: Int = 1)

/** Metadata space belongs to the whole rail, including cards whose service credit disappears. */
internal fun NewShelf.showsCredits() = items.any { it.credit.newPageLabel().isNotBlank() }

@Serializable
data class NewPage(val shelves: List<NewShelf>, val header: NewItem? = null)

/** Public editorial listings only. Keep the compact page model, never the HTML or playback payload. */
object NewCatalog {
    const val HOME = "https://music.apple.com/in/new"
    private const val MAX_AGE = 60 * 60 * 1000L
    private val client by lazy { Http.transportClient.newBuilder().callTimeout(22, TimeUnit.SECONDS).build() }
    private val pages = object : LinkedHashMap<String, Pair<Long, NewPage>>(12, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, NewPage>>) = size > 12
    }
    fun cached(url: String) = synchronized(pages) { pages[url]?.second }

    suspend fun load(url: String, cache: File, refresh: Boolean = false,
        onCached: suspend (NewPage) -> Unit = {}): NewPage = withContext(Dispatchers.IO) {
        require(catalogUrl(url) == url)
        val market = url.removePrefix("https://music.apple.com/").substringBefore('/')
        // Only public entry pages go on disk. Deep links and listener-specific
        // recommendations must never create an unbounded set of cache files.
        val topic = ExploreTopic.entries.firstOrNull { it.url(market) == url }
        val file = when {
            url == HOME -> File(cache, "new-catalog-in-v1.json")
            topic != null && market.matches(Regex("[a-z]{2}")) -> File(cache, "explore-$market-${topic.name}.json")
            else -> null
        }
        val now = System.currentTimeMillis()
        val old = synchronized(pages) { pages[url] }
        if (!refresh && old != null && now - old.first in 0 until MAX_AGE) return@withContext old.second
        val disk = if (file != null && old == null && file.isFile) runCatching {
            file.lastModified() to Json.decodeFromString<NewPage>(file.readText())
        }.getOrNull() else null
        if (!refresh && disk != null && now - disk.first in 0 until MAX_AGE) {
            synchronized(pages) { pages[url] = disk }
            return@withContext disk.second
        }
        // Keep the last successful layout visible while revalidating a stale disk entry.
        if (disk != null) onCached(disk.second)
        val result = try {
            val request = Request.Builder().url(url).header("Accept", "text/html")
                .header("Accept-Language", "en-IN,en;q=0.9").build()
            client.newCall(request).execute().use {
                check(it.isSuccessful)
                val body = it.body.string()
                ensureActive()
                parse(body)
            }
        } catch (e: Exception) {
            ensureActive()
            return@withContext old?.second ?: disk?.second ?: throw e
        }
        synchronized(pages) { pages[url] = now to result }
        if (file != null) runCatching {
            val tmp = File.createTempFile("new-catalog", ".tmp", cache)
            tmp.writeText(Json.encodeToString(result))
            if (!tmp.renameTo(file)) tmp.delete()
        }
        result
    }

    private fun JsonObject.str(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    private fun JsonObject.obj(key: String) = get(key) as? JsonObject ?: empty
    private val empty = JsonObject(emptyMap())
    private fun JsonObject.list(key: String) = (get(key) as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    private fun JsonObject.titles(key: String) = list(key).mapNotNull { it.str("title") }.joinToString(", ")
    private fun catalogUrl(value: String?): String? {
        val url = (if (value?.startsWith("/") == true) "https://music.apple.com$value" else value)?.toHttpUrlOrNull()
        return url?.takeIf { it.isHttps && it.host == "music.apple.com" && it.port == 443 }?.toString()
    }
    private fun JsonObject.art(w: Int, h: Int = w, crop: String = "cc"): String? {
        val path = obj("dictionary").str("url") ?: return null
        val url = path.replace("{w}", w.toString()).replace("{h}", h.toString())
            .replace("{c}", crop).replace("{f}", "webp").toHttpUrlOrNull()
        return url?.takeIf { it.isHttps && it.host.endsWith(".mzstatic.com") }?.toString()
    }

    // Only the silent motion artwork on a release header is a cover.
    // Never treat a track preview, music video or play button as artwork.
    private fun JsonObject.motionLink(key: String): String? {
        val url = obj("dictionary").obj(key).str("video")?.toHttpUrlOrNull() ?: return null
        return url.takeIf {
            it.isHttps && it.host == "mvod.itunes.apple.com" && it.port == 443 &&
                it.encodedPath.startsWith("/itunes-assets/") && it.encodedPath.endsWith(".m3u8")
        }?.toString()
    }

    private fun item(row: JsonObject, layout: NewLayout, header: Boolean = false, ranked: Boolean = false): NewItem? {
        val title = row.str("title") ?: row.titles("titleLinks").ifBlank { return null }
        val descriptor = row.obj("contentDescriptor")
        val intent = row.obj("segue").obj("destination").obj("intent")
        val url = catalogUrl(descriptor.str("url") ?: intent.obj("contentDescriptor").str("url")) ?: return null
        val art = row.obj("artwork")
        val tall = row.obj("tallArtwork")
        val hero = if (header) tall.art(768, 1024) else null
        val image = when {
            header -> hero ?: art.art(720)
            layout == NewLayout.FEATURE -> art.art(720, 480, "sr")
            layout == NewLayout.VIDEOS -> art.art(480, 270, "bf")
            layout == NewLayout.SONGS -> art.art(160)
            else -> art.art(360)
        }
        return NewItem(
            title, row.str("subtitle") ?: row.str("artistName") ?: row.titles("subtitleLinks"),
            url, descriptor.str("kind") ?: "link", image,
            tall.obj("dictionary").str("bgColor") ?: art.obj("dictionary").str("bgColor"),
            row.str("heading") ?: row.str("headline").orEmpty(),
            row.str("description") ?: row.obj("modalPresentationDescriptor").str("paragraphText").orEmpty(),
            row.obj("coverArtwork").art(180), row.str("showExplicitBadge") == "true",
            row.str("rankingText") ?: row.str("trackNumber")
                ?: row.str("headline")?.takeIf { ranked && (it.toIntOrNull() ?: 0) > 0 },
            row.str("duration")?.toIntOrNull()?.div(1000),
            row.titles("tertiaryLinks").ifBlank { null },
            tallHero = hero != null,
            motionTall = if (header) row.obj("tallVideoArtwork").motionLink("motionDetailTall") else null,
            motionSquare = if (header) row.obj("videoArtwork").motionLink("motionDetailSquare") else null,
        )
    }

    internal fun parse(html: String): NewPage {
        val start = html.indexOf("id=\"serialized-server-data\"")
        require(start >= 0)
        val json = html.substring(html.indexOf('>', start) + 1, html.indexOf("</script>", start))
        val sections = Json.parseToJsonElement(json).jsonObject.list("data").first().obj("data").list("sections")
        val hasPageHeading = sections.any { it.str("itemKind") == "headerComponentModel" }
        val header = sections.firstOrNull { it.str("itemKind") == "containerDetailHeaderLockup" }
            ?.list("items")?.firstOrNull()?.let { item(it, NewLayout.COVERS, header = true) }
        val shelves = sections.mapNotNull { section ->
            val layout = when (section.str("itemKind")) {
                "flowcaseLockup" -> NewLayout.FEATURE
                "squareLockup" -> NewLayout.COVERS
                "trackLockup" -> NewLayout.SONGS
                "horizontalLockup" -> NewLayout.EPISODES
                "verticalVideoLockup", "videoLockup" -> NewLayout.VIDEOS
                "linkComponentModel" -> NewLayout.LINKS
                else -> return@mapNotNull null
            }
            val link = section.obj("header").obj("item").obj("titleLink")
            val ranked = section.str("id")?.startsWith("most-played") == true ||
                link.str("url")?.contains("/new/top-charts/") == true
            val items = section.list("items").mapNotNull entries@{ row ->
                val entry = item(row, layout, ranked = ranked) ?: return@entries null
                if (header?.kind == "album" && layout == NewLayout.SONGS) {
                    entry.copy(image = entry.image ?: header.image, credit = entry.credit.ifBlank { header.credit }, album = header.title)
                } else entry
            }
            if (items.isEmpty()) return@mapNotNull null
            val rows = when (layout) {
                NewLayout.SONGS -> 4
                NewLayout.EPISODES -> 3
                else -> section.obj("presentation").obj("layout").str("numberOfRows")?.toIntOrNull()?.coerceIn(1, 2) ?: 1
            }
            // Give the local soundtrack the first feature slot when one is available.
            val ordered = if (layout == NewLayout.FEATURE && !hasPageHeading) items.sortedByDescending {
                it.heading.contains("Bollywood", ignoreCase = true)
            } else items
            NewShelf(link.str("title").orEmpty(), layout, ordered, catalogUrl(link.str("url")), rows)
        }
        require(shelves.isNotEmpty() || header != null)
        return NewPage(shelves, header)
    }
}
