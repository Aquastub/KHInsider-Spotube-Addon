package com.aquastub.khinsider.metadata

import org.spotube.plugin_interfaces.plugin_apis.metadata.album.MetadataAlbum
import org.spotube.plugin_interfaces.plugin_apis.metadata.album.MetadataAlbumType
import org.spotube.plugin_interfaces.plugin_apis.metadata.artist.MetadataArtist
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationResult
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationStrategy
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.Thumbnail
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrack
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrackAPI

class RealMetadataTrackAPI : MetadataTrackAPI {
    override suspend fun getTrack(id: String): MetadataTrack {
        require(id.startsWith("https://")) { "Invalid KHInsider track URL" }
        val filename = id.substringAfterLast('/').substringBefore('?')
        val title = filename
            .replace(Regex("""\\.(mp3|flac|ogg|m4a)$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^\\d+[._ -]*"""), "")
            .replace('_', ' ')
            .replace('+', ' ')
            .trim()
            .ifBlank { "Unknown track" }

        return MetadataTrack(
            id = id,
            title = title,
            durationMs = 0L,
            trackNumber = Regex("""^(\\d+)""").find(filename)?.groupValues?.get(1)?.toIntOrNull(),
            discNumber = null,
            artists = emptyList(),
            album = null,
            thumbnails = emptyList(),
            explicit = null,
            popularity = null,
            isrcCode = null,
            externalUri = id,
        )
    }

    override suspend fun savedTracks(
        pagination: PaginationStrategy?,
    ): PaginationResult<MetadataTrack> =
        PaginationResult(emptyList(), 0, null)

    override suspend fun isSavedTracks(ids: List<String>): List<Boolean> =
        ids.map { false }

    override suspend fun saveTracks(ids: List<String>) = Unit

    override suspend fun removeSavedTracks(ids: List<String>) = Unit

    override suspend fun recommendationsBasedOnTracks(
        seedTrackIds: List<String>,
        limit: Int,
    ): List<MetadataTrack> = emptyList()
}
