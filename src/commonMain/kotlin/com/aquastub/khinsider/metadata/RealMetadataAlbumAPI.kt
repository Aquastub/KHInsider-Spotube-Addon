package com.aquastub.khinsider.metadata

import org.spotube.plugin_interfaces.plugin_apis.metadata.album.*
import org.spotube.plugin_interfaces.plugin_apis.metadata.artist.MetadataArtist
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.*
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrack
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrackAPI

class RealMetadataAlbumAPI(private val tracks: MetadataTrackAPI) : MetadataAlbumAPI {
    override suspend fun getAlbum(id: String): MetadataAlbum.Detailed =
        MetadataAlbum.Detailed(null, emptyList(), 0, id, id.substringAfterLast('/').replace('-', ' '), null, emptyList(), MetadataAlbumType.Album, emptyList(), id)
    override suspend fun getTrackAlbum(track: MetadataTrack): MetadataAlbum.Detailed =
        (track.album as? MetadataAlbum.Detailed) ?: getAlbum(track.album?.id ?: "")
    override suspend fun getAlbumTracks(id: String, pagination: PaginationStrategy?): PaginationResult<MetadataTrack> =
        PaginationResult(emptyList(), 0, null)
    override suspend fun savedAlbums(pagination: PaginationStrategy?) = PaginationResult(emptyList<MetadataAlbum.Detailed>(), 0, null)
    override suspend fun isSavedAlbums(ids: List<String>) = ids.map { false }
    override suspend fun saveAlbums(ids: List<String>) = Unit
    override suspend fun removeSavedAlbums(ids: List<String>) = Unit
}
