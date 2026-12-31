package com.aquastub.khinsider.metadata

import org.spotube.plugin_interfaces.host_apis.HttpClientAPI
import org.spotube.plugin_interfaces.host_apis.HttpMethod
import org.spotube.plugin_interfaces.plugin_apis.metadata.album.MetadataAlbum
import org.spotube.plugin_interfaces.plugin_apis.metadata.album.MetadataAlbumType
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationResult
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationStrategy
import org.spotube.plugin_interfaces.plugin_apis.metadata.search.MetadataSearchAPI
import org.spotube.plugin_interfaces.plugin_apis.metadata.search.MetadataSearchResult
import org.spotube.plugin_interfaces.plugin_apis.metadata.search.MetadataSupportedSearchType
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrack

private const val BASE_URL = "https://downloads.khinsider.com"
private const val USER_AGENT = "Mozilla/5.0 (compatible; KHInsiderSpotube/0.7)"
private val AUDIO_FILE = Regex("""\.(mp3|flac|ogg|m4a)(?:[?#]|$)""", RegexOption.IGNORE_CASE)
private data class Link(val url: String, val text: String)
private data class AlbumPage(val url: String, val title: String, val tracks: List<MetadataTrack>)

class RealMetadataSearchAPI(private val http: HttpClientAPI) : MetadataSearchAPI {
    override val supportedSearchTypes = listOf(MetadataSupportedSearchType.TRACK, MetadataSupportedSearchType.ALBUM)

    override suspend fun search(query: String): List<MetadataSearchResult> {
        if (query.isBlank()) return emptyList()
        return findAlbums(query).flatMap { album ->
            listOf(MetadataSearchResult.Album(album.basic())) + album.tracks.map { MetadataSearchResult.Track(it) }
        }
    }

    override suspend fun searchTracks(query: String, pagination: PaginationStrategy?): PaginationResult<MetadataSearchResult.Track> =
        findAlbums(query).flatMap { it.tracks }.distinctBy { it.id }
            .map { MetadataSearchResult.Track(it) }.paginate(pagination)

    override suspend fun searchAlbums(query: String, pagination: PaginationStrategy?): PaginationResult<MetadataSearchResult.Album> =
        findAlbums(query).map { MetadataSearchResult.Album(it.basic()) }
            .distinctBy { it.data.id }.paginate(pagination)

    override suspend fun searchArtists(query: String, pagination: PaginationStrategy?): PaginationResult<MetadataSearchResult.Artist> =
        emptyList<MetadataSearchResult.Artist>().paginate(pagination)

    override suspend fun searchPlaylists(query: String, pagination: PaginationStrategy?): PaginationResult<MetadataSearchResult.Playlist> =
        emptyList<MetadataSearchResult.Playlist>().paginate(pagination)

    override suspend fun searchUsers(query: String, pagination: PaginationStrategy?): PaginationResult<MetadataSearchResult.User> =
        emptyList<MetadataSearchResult.User>().paginate(pagination)

    private suspend fun findAlbums(query: String): List<AlbumPage> {
        if (query.isBlank()) return emptyList()
        val searchUrl = "$BASE_URL/search?search=\${encode(query)}"
        val html = getText(searchUrl) ?: return emptyList()
        val urls = links(html, searchUrl).map { it.url }
            .filter { it.contains("/game-soundtracks/") && !AUDIO_FILE.containsMatchIn(it) }
            .distinct().take(12)
        return urls.mapNotNull { url ->
            val page = getText(url) ?: return@mapNotNull null
            val title = Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)
                .find(page)?.groupValues?.get(1)?.let(::clean)
                ?.substringBefore(" | ")?.substringBefore(" - KHInsider")
                ?.takeIf { it.isNotBlank() } ?: url.substringAfterLast("/").replace('-', ' ')
            val tracks = Regex("""<tr\b[^>]*>([\s\S]*?)</tr>""", RegexOption.IGNORE_CASE)
                .findAll(page).mapNotNull { row ->
                    val file = links(row.groupValues[1], url).firstOrNull { AUDIO_FILE.containsMatchIn(it.url) }
                        ?: return@mapNotNull null
                    val filename = file.url.substringAfterLast('/').substringBefore('?')
                    val trackTitle = file.text.takeIf { it.isNotBlank() && !it.equals("download", true) }
                        ?: filename.replace(Regex("""\.(mp3|flac|ogg|m4a)$""", RegexOption.IGNORE_CASE), "")
                            .replace(Regex("""^\d+[._ -]*"""), "").replace('_', ' ').replace('+', ' ')
                    if (trackTitle.isBlank()) return@mapNotNull null
                    MetadataTrack(
                        id = file.url, title = trackTitle, durationMs = 0L,
                        trackNumber = filename.takeWhile { it.isDigit() }.toIntOrNull(),
                        discNumber = null, artists = emptyList(),
                        album = MetadataAlbum.Detailed(
                            releaseDate = null, genres = emptyList(), trackCount = 0,
                            id = url, title = title, description = null, thumbnails = emptyList(),
                            albumType = MetadataAlbumType.Album, artists = emptyList(), externalUri = url,
                        ),
                        thumbnails = null, explicit = null, popularity = null,
                        isrcCode = null, externalUri = file.url,
                    )
                }.distinctBy { it.id }.toList()
            AlbumPage(url, title, tracks)
        }
    }

    private fun AlbumPage.basic() = MetadataAlbum.Basic(
        id = url, title = title, description = "Soundtrack on KHInsider",
        thumbnails = emptyList(), albumType = MetadataAlbumType.Album,
        artists = emptyList(), externalUri = url,
    )

    private suspend fun getText(url: String): String? = try {
        val response = http.request(
            method = HttpMethod.Get, url = url,
            requestHeaders = mapOf("User-Agent" to USER_AGENT, "Accept" to "text/html,*/*"),
            body = null,
        )
        if (response.statusCode in 200..299) response.body else null
    } catch (_: Throwable) { null }

    private fun links(html: String, base: String): List<Link> {
        val pattern = Regex("""<a\b[^>]*?href\s*=\s*["']([^"']+)["'][^>]*>([\s\S]*?)</a>""", RegexOption.IGNORE_CASE)
        return pattern.findAll(html).mapNotNull { match ->
            val raw = decode(match.groupValues[1].trim())
            val url = when {
                raw.startsWith("https://", true) -> raw
                raw.startsWith("//") -> "https:$raw"
                raw.startsWith("/") -> "$BASE_URL$raw"
                else -> base.substringBeforeLast("/") + "/" + raw
            }
            if (!allowed(url)) null else Link(url, clean(match.groupValues[2]))
        }.toList()
    }

    private fun allowed(url: String): Boolean {
        if (!url.startsWith("https://", true)) return false
        val host = url.substringAfter("://").substringBefore("/").substringBefore(":").lowercase()
        return host == "downloads.khinsider.com" || host == "vgmtreasurechest.com" ||
            host == "lambda.vgmtreasurechest.com"
    }

    private fun clean(value: String) = decode(value.replace(Regex("""<[^>]*>"""), " "))
        .replace(Regex("""\s+"""), " ").trim()

    private fun decode(value: String) = value.replace("&amp;", "&").replace("&quot;", "\"")
        .replace("&#39;", "'").replace("&apos;", "'").replace("&lt;", "<")
        .replace("&gt;", ">").replace("&nbsp;", " ")

    private fun encode(value: String): String {
        val hex = "0123456789ABCDEF"
        return buildString {
            value.encodeToByteArray().forEach { byte ->
                val c = byte.toInt() and 0xff
                if (c in 0x41..0x5a || c in 0x61..0x7a || c in 0x30..0x39 || c == 45 || c == 46 || c == 95 || c == 126) append(c.toChar())
                else { append('%'); append(hex[c shr 4]); append(hex[c and 15]) }
            }
        }
    }

    private fun <T> List<T>.paginate(strategy: PaginationStrategy?): PaginationResult<T> {
        val offset: Int
        val limit: Int
        when (strategy) {
            is PaginationStrategy.Offset -> { offset = strategy.offset.coerceAtLeast(0); limit = strategy.limit.coerceAtLeast(1) }
            is PaginationStrategy.Page -> { limit = strategy.pageSize.coerceAtLeast(1); offset = (strategy.page.coerceAtLeast(1) - 1) * limit }
            is PaginationStrategy.Cursor -> { offset = strategy.cursor?.toIntOrNull()?.coerceAtLeast(0) ?: 0; limit = strategy.limit.coerceAtLeast(1) }
            else -> { offset = 0; limit = 50 }
        }
        val items = drop(offset).take(limit)
        val next = if (offset + items.size < size) PaginationStrategy.Offset(offset + items.size, limit) else null
        return PaginationResult(items, size, next)
    }
}
