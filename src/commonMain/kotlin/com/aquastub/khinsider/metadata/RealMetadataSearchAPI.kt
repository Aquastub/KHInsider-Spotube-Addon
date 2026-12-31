package com.aquastub.khinsider.metadata

import org.spotube.plugin_interfaces.host_apis.HttpClientAPI
import org.spotube.plugin_interfaces.host_apis.HttpMethod
import org.spotube.plugin_interfaces.plugin_apis.metadata.album.MetadataAlbum
import org.spotube.plugin_interfaces.plugin_apis.metadata.album.MetadataAlbumType
import org.spotube.plugin_interfaces.plugin_apis.metadata.artist.MetadataArtist
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationResult
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationStrategy
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.Thumbnail
import org.spotube.plugin_interfaces.plugin_apis.metadata.search.MetadataSearchAPI
import org.spotube.plugin_interfaces.plugin_apis.metadata.search.MetadataSearchResult
import org.spotube.plugin_interfaces.plugin_apis.metadata.search.MetadataSupportedSearchType
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrack

private const val BASE_URL = "https://downloads.khinsider.com"
private const val USER_AGENT = "Mozilla/5.0 (compatible; KHInsiderSpotube/0.8)"
private val AUDIO_FILE = Regex("""\\.(mp3|flac|ogg|m4a)(?:[?#]|$)""", RegexOption.IGNORE_CASE)

private data class Link(val url: String, val text: String)
private data class AlbumPage(
    val url: String,
    val title: String,
    val description: String?,
    val releaseDate: String?,
    val artists: List<MetadataArtist.Basic>,
    val thumbnails: List<Thumbnail>,
    val tracks: List<MetadataTrack>,
)

class RealMetadataSearchAPI(private val http: HttpClientAPI) : MetadataSearchAPI {
    override val supportedSearchTypes = listOf(
        MetadataSupportedSearchType.TRACK,
        MetadataSupportedSearchType.ALBUM,
    )

    override suspend fun search(query: String): List<MetadataSearchResult> {
        if (query.isBlank()) return emptyList()
        return findAlbums(query).flatMap { album ->
            listOf(MetadataSearchResult.Album(album.basic())) +
                album.tracks.map { MetadataSearchResult.Track(it) }
        }
    }

    override suspend fun searchTracks(
        query: String,
        pagination: PaginationStrategy?,
    ): PaginationResult<MetadataSearchResult.Track> =
        findAlbums(query).flatMap { it.tracks }.distinctBy { it.id }
            .map { MetadataSearchResult.Track(it) }.paginate(pagination)

    override suspend fun searchAlbums(
        query: String,
        pagination: PaginationStrategy?,
    ): PaginationResult<MetadataSearchResult.Album> =
        findAlbums(query).map { MetadataSearchResult.Album(it.basic()) }
            .distinctBy { it.data.id }.paginate(pagination)

    override suspend fun searchArtists(
        query: String,
        pagination: PaginationStrategy?,
    ): PaginationResult<MetadataSearchResult.Artist> =
        emptyList<MetadataSearchResult.Artist>().paginate(pagination)

    override suspend fun searchPlaylists(
        query: String,
        pagination: PaginationStrategy?,
    ): PaginationResult<MetadataSearchResult.Playlist> =
        emptyList<MetadataSearchResult.Playlist>().paginate(pagination)

    override suspend fun searchUsers(
        query: String,
        pagination: PaginationStrategy?,
    ): PaginationResult<MetadataSearchResult.User> =
        emptyList<MetadataSearchResult.User>().paginate(pagination)

    private suspend fun findAlbums(query: String): List<AlbumPage> {
        if (query.isBlank()) return emptyList()
        val searchUrl = "$BASE_URL/search?search=${encode(query)}"
        val html = getText(searchUrl) ?: return emptyList()
        val urls = links(html, searchUrl).map { it.url }
            .filter {
                it.contains("/game-soundtracks/album/") && !AUDIO_FILE.containsMatchIn(it)
            }
            .distinct()
            .take(12)

        return urls.mapNotNull { url ->
            val page = getText(url) ?: return@mapNotNull null
            val title = Regex("""<title[^>]*>([\\s\\S]*?)</title>""", RegexOption.IGNORE_CASE)
                .find(page)?.groupValues?.get(1)?.let(::clean)
                ?.substringBefore(" | ")?.substringBefore(" - KHInsider")
                ?.takeIf { it.isNotBlank() }
                ?: url.substringAfterLast("/").replace('-', ' ')

            val infoLink = links(page, url).firstOrNull {
                it.url.endsWith(".info.txt", ignoreCase = true)
            }?.url
            val info = infoLink?.let { getText(it) }
            val infoFields = parseInfoFile(info.orEmpty())
            val description = infoFields["Description"]?.takeIf { it.isNotBlank() }
                ?: extractDescription(page)
            val releaseDate = infoFields["Year"]?.takeIf { it.isNotBlank() }
                ?: Regex("""Year:\\s*(\\d{4})""", RegexOption.IGNORE_CASE)
                    .find(clean(page))?.groupValues?.get(1)
            val artists = extractArtists(description).map { name ->
                MetadataArtist.Basic(
                    id = "khinsider-artist:${name.lowercase()}",
                    name = name,
                    thumbnails = emptyList(),
                    externalUri = null,
                )
            }
            val artwork = extractArtwork(page, url)

            val rows = Regex("""<tr\\b[^>]*>([\\s\\S]*?)</tr>""", RegexOption.IGNORE_CASE)
            val parsedTracks = rows.findAll(page).mapNotNull { rowMatch ->
                val row = rowMatch.groupValues[1]
                val file = links(row, url).firstOrNull { AUDIO_FILE.containsMatchIn(it.url) }
                    ?: return@mapNotNull null
                val filename = file.url.substringAfterLast('/').substringBefore('?')
                val trackTitle = file.text.takeIf {
                    it.isNotBlank() && !it.equals("download", true)
                } ?: filenameTitle(filename)
                if (trackTitle.isBlank()) return@mapNotNull null

                val rowText = clean(row)
                val durationMs = Regex("""(?<!\\d)(\\d{1,3}):(\\d{2})(?!\\d)""")
                    .find(rowText)?.let {
                        (it.groupValues[1].toLong() * 60L + it.groupValues[2].toLong()) * 1000L
                    } ?: 0L

                val cells = Regex("""<td\\b[^>]*>([\\s\\S]*?)</td>""", RegexOption.IGNORE_CASE)
                    .findAll(row).map { clean(it.groupValues[1]) }.toList()
                val titleCellIndex = cells.indexOfFirst { it.contains(trackTitle, ignoreCase = true) }
                val numberCells = if (titleCellIndex > 0) {
                    cells.take(titleCellIndex).mapNotNull { it.trim().trimEnd('.').toIntOrNull() }
                } else emptyList()
                val discNumber = numberCells.getOrNull(numberCells.size - 2)
                val trackNumber = numberCells.lastOrNull()
                    ?: Regex("""^(\\d+)""").find(filename)?.groupValues?.get(1)?.toIntOrNull()

                val detailedAlbum = MetadataAlbum.Detailed(
                    releaseDate = releaseDate,
                    genres = emptyList(),
                    trackCount = 0,
                    id = url,
                    title = title,
                    description = description,
                    thumbnails = artwork,
                    albumType = MetadataAlbumType.Album,
                    artists = artists,
                    externalUri = url,
                )
                MetadataTrack(
                    id = file.url,
                    title = trackTitle,
                    durationMs = durationMs,
                    trackNumber = trackNumber,
                    discNumber = discNumber,
                    artists = artists,
                    album = detailedAlbum,
                    thumbnails = artwork,
                    explicit = null,
                    popularity = null,
                    isrcCode = null,
                    externalUri = file.url,
                )
            }.distinctBy { it.id }.toList()

            val tracks = parsedTracks.map { track ->
                track.copy(album = track.album?.copy(trackCount = parsedTracks.size))
            }
            AlbumPage(url, title, description, releaseDate, artists, artwork, tracks)
        }
    }

    private fun AlbumPage.basic() = MetadataAlbum.Basic(
        id = url,
        title = title,
        description = description ?: "Soundtrack on KHInsider",
        thumbnails = thumbnails,
        albumType = MetadataAlbumType.Album,
        artists = artists,
        externalUri = url,
    )

    private suspend fun getText(url: String): String? = try {
        if (isAllowed(url)) {
            val response = http.request(
                method = HttpMethod.Get,
                url = url,
                requestHeaders = mapOf(
                    "User-Agent" to USER_AGENT,
                    "Accept" to "text/html,text/plain,*/*",
                ),
                body = null,
            )
            if (response.statusCode in 200..299) response.body else null
        } else null
    } catch (_: Throwable) {
        null
    }

    private fun parseInfoFile(text: String): Map<String, String> {
        val fields = mutableMapOf<String, String>()
        var activeKey: String? = null
        val description = mutableListOf<String>()
        for (line in text.removePrefix("\\uFEFF").lines()) {
            val match = Regex("""^([A-Za-z][A-Za-z ]*):\\s*(.*)$""").matchEntire(line.trim())
            if (match != null) {
                activeKey = match.groupValues[1].trim()
                fields[activeKey] = match.groupValues[2].trim()
            } else if (activeKey == "Description" && line.isNotBlank()) {
                description += line.trim()
            }
        }
        if (description.isNotEmpty()) fields["Description"] = description.joinToString(" ")
        return fields
    }

    private fun extractDescription(html: String): String? {
        val section = Regex(
            """<h[1-6][^>]*>\\s*Description\\s*</h[1-6]>([\\s\\S]*?)(?:<h[1-6]|</body>)""",
            RegexOption.IGNORE_CASE,
        ).find(html)?.groupValues?.get(1)
        return section?.let(::clean)?.takeIf { it.isNotBlank() }
    }

    private fun extractArtists(description: String?): List<String> {
        if (description.isNullOrBlank()) return emptyList()
        val match = Regex(
            """(?:composed\\s+by|music\\s+by|artist(?:s)?\\s*[:=-]?|\\bby)\\s+([^.!?\\n]+)""",
            RegexOption.IGNORE_CASE,
        ).find(description) ?: return emptyList()
        val name = match.groupValues[1]
            .replace(Regex("""\\s*[+|,;].*$"""), "")
            .replace(Regex("""\\s+\\d{4}$"""), "")
            .trim()
        return if (name.isBlank() || name.length > 80) emptyList() else listOf(name)
    }

    private fun extractArtwork(html: String, base: String): List<Thumbnail> {
        val metaTag = Regex("""<meta\\b[^>]*>""", RegexOption.IGNORE_CASE)
            .findAll(html).firstOrNull { it.value.contains("og:image", ignoreCase = true) }?.value
        val metaImage = metaTag?.let {
            Regex("""content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .find(it)?.groupValues?.get(1)
        }
        val imageSource = metaImage ?: Regex(
            """<img\\b[^>]*(?:src|data-src)=["']([^"']+)["'][^>]*>""",
            RegexOption.IGNORE_CASE,
        ).findAll(html).mapNotNull { it.groupValues.getOrNull(1) }
            .firstOrNull { it.contains("album", true) || it.contains("cover", true) }
        val resolved = imageSource?.let { resolveUrl(decode(it), base) }
            ?.takeIf { isAllowed(it) && isImageUrl(it) }
            ?: return emptyList()
        return listOf(Thumbnail(url = resolved, width = 500, height = 500))
    }

    private fun filenameTitle(filename: String): String =
        decode(filename)
            .replace(Regex("""\\.(mp3|flac|ogg|m4a)$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^\\d+[._ -]*"""), "")
            .replace('_', ' ')
            .replace('+', ' ')
            .trim()

    private fun links(html: String, base: String): List<Link> {
        val pattern = Regex(
            """<a\\b[^>]*?href\\s*=\\s*["']([^"']+)["'][^>]*>([\\s\\S]*?)</a>""",
            RegexOption.IGNORE_CASE,
        )
        return pattern.findAll(html).mapNotNull { match ->
            val url = resolveUrl(decode(match.groupValues[1].trim()), base)
            if (!isAllowed(url)) null else Link(url, clean(match.groupValues[2]))
        }.toList()
    }

    private fun resolveUrl(raw: String, base: String): String = when {
        raw.startsWith("https://", true) || raw.startsWith("http://", true) -> raw
        raw.startsWith("//") -> "https:$raw"
        raw.startsWith("/") -> "$BASE_URL$raw"
        else -> base.substringBeforeLast("/") + "/" + raw
    }

    private fun isAllowed(url: String): Boolean {
        if (!url.startsWith("https://", true)) return false
        val host = url.substringAfter("://").substringBefore("/").substringBefore(":").lowercase()
        return host == "downloads.khinsider.com" ||
            host == "images.khinsider.com" ||
            host == "vgmtreasurechest.com" ||
            host == "lambda.vgmtreasurechest.com"
    }

    private fun isImageUrl(url: String): Boolean =
        Regex("""\\.(png|jpe?g|webp)(?:[?#]|$)""", RegexOption.IGNORE_CASE).containsMatchIn(url)

    private fun clean(value: String): String = decode(value.replace(Regex("""<[^>]*>"""), " "))
        .replace(Regex("""\\s+"""), " ").trim()

    private fun decode(value: String): String = value
        .replace("&amp;", "&").replace("&quot;", "\"")
        .replace("&#39;", "'").replace("&apos;", "'")
        .replace("&lt;", "<").replace("&gt;", ">")
        .replace("&nbsp;", " ").replace("&#x27;", "'")

    private fun encode(value: String): String {
        val hex = "0123456789ABCDEF"
        return buildString {
            value.encodeToByteArray().forEach { byte ->
                val c = byte.toInt() and 0xff
                if (c in 0x41..0x5a || c in 0x61..0x7a || c in 0x30..0x39 ||
                    c == 45 || c == 46 || c == 95 || c == 126
                ) append(c.toChar())
                else {
                    append('%')
                    append(hex[c shr 4])
                    append(hex[c and 15])
                }
            }
        }
    }

    private fun <T> List<T>.paginate(strategy: PaginationStrategy?): PaginationResult<T> {
        val offset: Int
        val limit: Int
        when (strategy) {
            is PaginationStrategy.Offset -> {
                offset = strategy.offset.coerceAtLeast(0)
                limit = strategy.limit.coerceAtLeast(1)
            }
            is PaginationStrategy.Page -> {
                limit = strategy.pageSize.coerceAtLeast(1)
                offset = (strategy.page.coerceAtLeast(1) - 1) * limit
            }
            is PaginationStrategy.Cursor -> {
                offset = strategy.cursor?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                limit = strategy.limit.coerceAtLeast(1)
            }
            else -> {
                offset = 0
                limit = 50
            }
        }
        val items = drop(offset).take(limit)
        val next = if (offset + items.size < size) {
            PaginationStrategy.Offset(offset + items.size, limit)
        } else null
        return PaginationResult(items, size, next)
    }
}
