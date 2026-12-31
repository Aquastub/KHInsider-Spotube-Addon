package com.aquastub.khinsider.audio

import org.spotube.plugin_interfaces.host_apis.HttpClientAPI
import org.spotube.plugin_interfaces.host_apis.HttpMethod
import org.spotube.plugin_interfaces.plugin_apis.audio.AudioAPI
import org.spotube.plugin_interfaces.plugin_apis.audio.AudioFormat
import org.spotube.plugin_interfaces.plugin_apis.audio.AudioQuality
import org.spotube.plugin_interfaces.plugin_apis.audio.AudioSource
import org.spotube.plugin_interfaces.plugin_apis.audio.AudioStream
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.Thumbnail
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrack

private const val BASE_URL = "https://downloads.khinsider.com"
private const val USER_AGENT = "Mozilla/5.0 (compatible; KHInsiderSpotube/0.6)"
private val AUDIO_PATH = Regex("""\.(mp3|flac|ogg|m4a)(?:[?#]|$)""", RegexOption.IGNORE_CASE)

private data class HtmlLink(val href: String, val label: String)

class RealAudioAPI(private val http: HttpClientAPI) : AudioAPI {
    override val supportedQualities: List<AudioFormat> = listOf(
        AudioFormat("mp3", "mp3", listOf(AudioQuality.Lossy(320))),
        AudioFormat("vorbis", "ogg", listOf(AudioQuality.Lossy(256))),
        AudioFormat("aac", "m4a", listOf(AudioQuality.Lossy(256))),
        AudioFormat("flac", "flac", listOf(AudioQuality.Lossless(44100, 2))),
    )

    override suspend fun getStreamsByTrack(track: MetadataTrack): List<AudioSource> {
        val artistNames = track.artists.map { it.name }
        val query = (listOf(track.title) + artistNames).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return emptyList()

        return searchResults(query, track.thumbnails.orEmpty())
            .map { source ->
                source.copy(confidence = relevance(source.title, track.title))
            }
            .sortedByDescending { it.confidence }
            .take(12)
    }

    override suspend fun search(query: String): List<AudioSource> =
        searchResults(query, emptyList())

    override suspend fun getStreamsOfAudioSource(source: AudioSource.Basic): List<AudioSource.Streamed> {
        val pageUrl = source.externalUri ?: source.id
        if (!isAllowedUrl(pageUrl)) return emptyList()

        val directUrls = if (isAudioUrl(pageUrl)) {
            listOf(pageUrl)
        } else {
            val html = getText(pageUrl) ?: return emptyList()
            parseLinks(html, pageUrl).map { it.href }.filter { isAllowedUrl(it) && isAudioUrl(it) }
        }

        val streams = directUrls.distinct().mapNotNull { url ->
            val ext = AUDIO_PATH.find(url)?.groupValues?.getOrNull(1)?.lowercase() ?: return@mapNotNull null
            val stream = when (ext) {
                "flac" -> AudioStream.Lossless(
                    url = url,
                    codec = "flac",
                    container = "flac",
                    sampleRate = 44100,
                    channels = 2,
                )
                "ogg" -> AudioStream.Lossy(
                    url = url,
                    codec = "vorbis",
                    container = "ogg",
                    bitrate = 256000,
                )
                "m4a" -> AudioStream.Lossy(
                    url = url,
                    codec = "aac",
                    container = "m4a",
                    bitrate = 256000,
                )
                else -> AudioStream.Lossy(
                    url = url,
                    codec = "mp3",
                    container = "mp3",
                    bitrate = 320000,
                )
            }
            stream
        }

        if (streams.isEmpty()) return emptyList()
        return listOf(
            AudioSource.Streamed(
                id = source.id,
                title = source.title,
                artist = source.artist,
                album = source.album,
                thumbnails = source.thumbnails,
                externalUri = source.externalUri,
                confidence = source.confidence,
                streams = streams,
            )
        )
    }

    private suspend fun searchResults(query: String, thumbnails: List<Thumbnail>): List<AudioSource.Basic> {
        if (query.isBlank()) return emptyList()
        val searchUrl = "$BASE_URL/search?search=${encodeQuery(query)}"
        val searchHtml = getText(searchUrl) ?: return emptyList()
        val albumUrls = parseLinks(searchHtml, searchUrl)
            .map { it.href }
            .filter {
                isAllowedUrl(it) &&
                    (it.contains("/game-soundtracks/album/", ignoreCase = true) ||
                        it.contains("/game-soundtracks/", ignoreCase = true))
            }
            .distinct()
            .take(8)

        val results = mutableListOf<AudioSource.Basic>()
        for (albumUrl in albumUrls) {
            val albumHtml = getText(albumUrl) ?: continue
            val rows = Regex("""<tr\b[^>]*>([\s\S]*?)</tr>""", RegexOption.IGNORE_CASE)
            for (row in rows.findAll(albumHtml)) {
                val link = parseLinks(row.groupValues[1], albumUrl)
                    .firstOrNull { isAllowedUrl(it.href) && isAudioUrl(it.href) }
                    ?: continue
                val title = link.label.takeIf { it.isNotBlank() && !it.equals("download", true) }
                    ?: filenameTitle(link.href)
                if (title.isBlank()) continue
                results += AudioSource.Basic(
                    id = link.href,
                    title = title,
                    artist = null,
                    album = null,
                    thumbnails = thumbnails,
                    externalUri = link.href,
                    confidence = relevance(title, query),
                )
            }
        }
        return results.distinctBy { it.externalUri }
            .sortedByDescending { it.confidence }
            .take(30)
    }

    private suspend fun getText(url: String): String? = try {
        val response = http.request(
            method = HttpMethod.Get,
            url = url,
            requestHeaders = mapOf("User-Agent" to USER_AGENT, "Accept" to "text/html,*/*"),
            body = null,
        )
        if (response.statusCode in 200..299) response.body else null
    } catch (_: Throwable) {
        null
    }

    private fun parseLinks(html: String, baseUrl: String): List<HtmlLink> {
        val pattern = Regex(
            """<a\b[^>]*?href\s*=\s*["']([^"']+)["'][^>]*>([\s\S]*?)</a>""",
            RegexOption.IGNORE_CASE,
        )
        return pattern.findAll(html).mapNotNull { match ->
            val href = resolveUrl(decodeHtml(match.groupValues[1].trim()), baseUrl)
            if (href.isBlank() || href.startsWith("javascript:", true) || href.startsWith("mailto:", true)) {
                null
            } else {
                HtmlLink(href, stripTags(match.groupValues[2]))
            }
        }.toList()
    }

    private fun resolveUrl(href: String, baseUrl: String): String {
        if (href.startsWith("https://", true) || href.startsWith("http://", true)) return href
        if (href.startsWith("//")) return "https:$href"
        if (href.startsWith("/")) return "https://${baseUrl.substringAfter("://").substringBefore("/")}$href"
        return baseUrl.substringBeforeLast("/") + "/" + href
    }

    private fun isAllowedUrl(url: String): Boolean {
        if (!url.startsWith("https://", true)) return false
        val host = url.substringAfter("://").substringBefore("/").substringBefore(":").lowercase()
        return host == "downloads.khinsider.com" ||
            host == "vgmtreasurechest.com" ||
            host == "lambda.vgmtreasurechest.com"
    }

    private fun isAudioUrl(url: String): Boolean = AUDIO_PATH.containsMatchIn(url)

    private fun stripTags(value: String): String =
        decodeHtml(value.replace(Regex("""<[^>]*>"""), " "))
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun decodeHtml(value: String): String = value
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")

    private fun filenameTitle(url: String): String =
        decodeHtml(url.substringAfterLast("/").substringBefore("?"))
            .replace(Regex("""\.(mp3|flac|ogg|m4a)$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^\d+[._ -]*"""), "")
            .replace("+", " ")
            .replace("_", " ")
            .trim()

    private fun relevance(candidate: String, target: String): Float {
        val candidateWords = normalize(candidate).split(" ").filter { it.isNotBlank() }.toSet()
        val targetWords = normalize(target).split(" ").filter { it.isNotBlank() }.toSet()
        if (candidateWords.isEmpty() || targetWords.isEmpty()) return 0f
        return targetWords.count { it in candidateWords }.toFloat() / targetWords.size.toFloat()
    }

    private fun normalize(value: String): String =
        value.lowercase().replace(Regex("""[^a-z0-9]+"""), " ").trim()

    private fun encodeQuery(value: String): String {
        val hex = "0123456789ABCDEF"
        return buildString {
            value.encodeToByteArray().forEach { byte ->
                val code = byte.toInt() and 0xff
                if ((code in 0x41..0x5a) || (code in 0x61..0x7a) ||
                    (code in 0x30..0x39) || code == 0x2d || code == 0x2e ||
                    code == 0x5f || code == 0x7e
                ) {
                    append(code.toChar())
                } else {
                    append('%')
                    append(hex[code shr 4])
                    append(hex[code and 0x0f])
                }
            }
        }
    }
}
