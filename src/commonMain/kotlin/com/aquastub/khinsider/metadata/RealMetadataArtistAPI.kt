package com.aquastub.khinsider.metadata

import org.spotube.plugin_interfaces.plugin_apis.metadata.album.MetadataAlbum
import org.spotube.plugin_interfaces.plugin_apis.metadata.artist.*
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.*
import org.spotube.plugin_interfaces.plugin_apis.metadata.playlist.MetadataPlaylist
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrack

class RealMetadataArtistAPI : MetadataArtistAPI {
    override suspend fun getArtist(id: String) = MetadataArtist.Detailed(emptyList(), null, null, id, id.removePrefix("khinsider-artist:"), emptyList(), null)
    override suspend fun artistOverview(id: String) = MetadataArtistOverview(getArtist(id), emptyList(), PaginationResult(emptyList(),0,null), PaginationResult(emptyList(),0,null), PaginationResult(emptyList(),0,null))
    override suspend fun getArtistTop10Tracks(id: String): List<MetadataTrack> = emptyList()
    override suspend fun relatedArtists(id: String, pagination: PaginationStrategy?) = PaginationResult(emptyList<MetadataArtist.Basic>(),0,null)
    override suspend fun featuredPlaylists(id: String, pagination: PaginationStrategy?) = PaginationResult(emptyList<MetadataPlaylist>(),0,null)
    override suspend fun getArtistAlbums(id: String, pagination: PaginationStrategy?) = PaginationResult(emptyList<MetadataAlbum.Detailed>(),0,null)
    override suspend fun savedArtists(pagination: PaginationStrategy?) = PaginationResult(emptyList<MetadataArtist.Detailed>(),0,null)
    override suspend fun isSavedArtists(ids: List<String>) = ids.map { false }
    override suspend fun saveArtists(ids: List<String>) = Unit
    override suspend fun removeSavedArtists(ids: List<String>) = Unit
}
