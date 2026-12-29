package com.music.bitchord.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.AtomicFile
import com.music.bitchord.BuildConfig
import com.music.bitchord.data.AppUpdateChecker.UpdateInfo
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request

/** Public GitHub releases. OTA entries describe already-live content and service changes. */
object ReleaseFeed {
    const val REPO = "atul-k-dev/akmusic-releases"
    const val WEBSITE = "https://github.com/$REPO/releases"
    const val INTERVAL_MS = 15 * 60_000L
    private const val PREFS = "akmusic_updates"
    private const val AUTO = "wifi_download"
    private const val READ = "read_notes"
    private const val PAGE_SIZE = 100
    private val numericTag = Regex("""[vV]?(\d{1,6}(?:\.\d{1,6}){1,3})""")
    private val otaTag = Regex("""ota[-.][a-zA-Z0-9._-]{1,80}""", RegexOption.IGNORE_CASE)
    private val json = Json { ignoreUnknownKeys = true }
    private val refreshLock = Mutex()
    private var initialized = false
    private var lastSuccess: Long? = null

    data class State(
        val entries: List<UpdateInfo> = emptyList(),
        val read: Set<String> = emptySet(),
        val loading: Boolean = false,
        val offline: Boolean = false,
        val autoDownload: Boolean = true,
        val upgradedTo: String? = null,
    ) {
        fun isUnread(item: UpdateInfo) =
            (item.isOta || item.version == upgradedTo) && item.tag !in read
        val unread get() = entries.firstOrNull(::isUnread)
    }

    private val _state = MutableStateFlow(State())
    val state = _state.asStateFlow()

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun markRead(context: Context, item: UpdateInfo) {
        if (!_state.value.isUnread(item)) return
        val read = _state.value.read + item.tag
        prefs(context).edit().putStringSet(READ, read).apply()
        _state.update { it.copy(read = read) }
    }

    fun setAutoDownload(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(AUTO, enabled).apply()
        _state.update { it.copy(autoDownload = enabled) }
        if (enabled) prefetch(context)
    }

    private fun prefetch(context: Context) {
        if (!_state.value.autoDownload || AppUpdateChecker.available.value == null) return
        val network = context.getSystemService(ConnectivityManager::class.java) ?: return
        val caps = network.getNetworkCapabilities(network.activeNetwork) ?: return
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        ) AppUpdateChecker.startDownload(context, automatic = true)
    }

    private fun JsonObject.field(key: String) = this[key]?.jsonPrimitive?.contentOrNull

    internal fun parse(releases: JsonArray, abis: List<String>, prefix: String): List<UpdateInfo> =
        releases.filterIsInstance<JsonObject>().mapNotNull { release ->
            runCatching {
                val tag = release.field("tag_name") ?: return@mapNotNull null
                val ota = otaTag.matches(tag)
                if (release.field("draft") == "true" || (!ota && release.field("prerelease") == "true")) {
                    return@mapNotNull null
                }
                val tv = prefix == "AKMUSICTV-"
                val version = if (ota) tag else numericTag.matchEntire(tag)?.groupValues?.get(1)
                    ?: return@mapNotNull null
                val published = Instant.parse(release.field("published_at") ?: return@mapNotNull null).toEpochMilli()
                val asset = if (ota) null else AppUpdateChecker.selectUpdateApk(release, abis, prefix)
                    ?.takeIf { it.url.startsWith("$WEBSITE/download/$tag/") }
                if (tv && asset == null) return@mapNotNull null
                val notes = release.field("body")?.trim()?.takeIf(String::isNotEmpty)
                val title = release.field("name")?.trim()?.takeIf(String::isNotEmpty)
                if (ota && notes == null && title == null) return@mapNotNull null
                UpdateInfo(
                    version = version,
                    tag = tag,
                    title = title ?: if (ota) "AKMUSIC" else "AKMUSIC $version",
                    releaseUrl = "$WEBSITE/tag/$tag",
                    apkUrl = asset?.url,
                    apkSha256 = asset?.sha256,
                    apkSize = asset?.size,
                    notes = notes,
                    publishedAt = published,
                    isOta = ota,
                )
            }.getOrNull()
        }.distinctBy { it.tag }.sortedByDescending { it.publishedAt }

    internal fun upgrade(entries: List<UpdateInfo>, current: String): UpdateInfo? =
        entries.filter { !it.isOta && it.apkUrl != null && it.apkSha256 != null && (it.apkSize ?: 0) > 0 }
            .fold(null as UpdateInfo?) { best, item ->
                if (AppUpdateChecker.isNewer(item.version, best?.version ?: current)) item else best
            }

    private fun load(): List<UpdateInfo> {
        val releases = mutableListOf<JsonObject>()
        var page = 1
        do {
            val request = Request.Builder()
                .url("https://api.github.com/repos/$REPO/releases?per_page=$PAGE_SIZE&page=$page")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "AKMUSIC-Android/" + BuildConfig.VERSION_NAME)
                .build()
            val chunk = Http.transportClient.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "GitHub HTTP ${response.code}" }
                json.parseToJsonElement(checkNotNull(response.body).string()).jsonArray
            }
            releases.addAll(chunk.filterIsInstance<JsonObject>())
            page++
        } while (chunk.size == PAGE_SIZE)
        return parse(JsonArray(releases), android.os.Build.SUPPORTED_ABIS.toList(), BuildConfig.UPDATE_APK_PREFIX)
    }

    private fun publish(entries: List<UpdateInfo>) {
        _state.update { it.copy(entries = entries) }
        // The public repository ships production builds. Never prompt a dev install to replace itself.
        val canInstall = BuildConfig.APPLICATION_ID == "com.music.aksong" || BuildConfig.UPDATE_APK_PREFIX == "AKMUSICTV-"
        AppUpdateChecker.offer(if (canInstall) upgrade(entries, BuildConfig.VERSION_NAME) else null)
    }

    suspend fun refresh(context: Context, force: Boolean = false) = withContext(Dispatchers.IO) {
        refreshLock.withLock {
            val cache = AtomicFile(File(context.cacheDir, "akmusic-releases.json"))
            if (!initialized) {
                val settings = prefs(context)
                val installed = context.packageManager.getPackageInfo(context.packageName, 0)
                _state.update { it.copy(
                    upgradedTo = installed.versionName?.takeIf { installed.lastUpdateTime > installed.firstInstallTime },
                    read = settings.getStringSet(READ, emptySet()).orEmpty().toSet(),
                    autoDownload = settings.getBoolean(AUTO, true),
                ) }
                runCatching { json.decodeFromString<List<UpdateInfo>>(cache.readFully().decodeToString()) }
                    .getOrNull()?.let {
                        publish(it)
                        AppUpdateChecker.restoreCache(context)
                    }
                initialized = true
            }
            if (!force && lastSuccess?.let { SystemClock.elapsedRealtime() - it < INTERVAL_MS } == true) {
                prefetch(context)
                return@withLock
            }
            _state.update { it.copy(loading = true) }
            try {
                val entries = load()
                publish(entries)
                AppUpdateChecker.restoreCache(context)
                lastSuccess = SystemClock.elapsedRealtime()
                _state.update { it.copy(offline = false) }
                runCatching {
                    val out = cache.startWrite()
                    try {
                        out.write(json.encodeToString(entries).encodeToByteArray())
                        cache.finishWrite(out)
                    } catch (failure: Exception) {
                        cache.failWrite(out)
                    }
                }
                prefetch(context)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.update { it.copy(offline = true) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }
}
