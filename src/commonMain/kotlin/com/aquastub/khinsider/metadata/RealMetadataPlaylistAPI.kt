package com.aquastub.khinsider.metadata

import org.spotube.plugin_interfaces.plugin_apis.metadata.common.*
import org.spotube.plugin_interfaces.plugin_apis.metadata.playlist.*
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrack
import org.spotube.plugin_interfaces.plugin_apis.metadata.user.MetadataUser

class RealMetadataPlaylistAPI : MetadataPlaylistAPI {
    override suspend fun getPlaylist(id: String) = MetadataPlaylist(id, id, "KHInsider does not provide user playlists", emptyList(), 0, id, null)
    override suspend fun getPlaylistTracks(id: String, pagination: PaginationStrategy?) = PaginationResult(emptyList<MetadataTrack>(),0,null)
    override suspend fun savedPlaylists(pagination: PaginationStrategy?) = PaginationResult(emptyList<MetadataPlaylist>(),0,null)
    override suspend fun isSavedPlaylists(ids: List<String>) = ids.map { false }
    override suspend fun savePlaylists(ids: List<String>) = Unit
    override suspend fun removeSavedPlaylists(ids: List<String>) = Unit
    override suspend fun createPlaylist(name: String, description: String?, isPublic: Boolean, isCollaborating: Boolean, imageBase64: String, trackIds: List<String>) =
        throw UnsupportedOperationException("KHInsider does not support creating playlists")
    override suspend fun updatePlaylist(id: String, name: String?, description: String?, isPublic: Boolean?, isCollaborating: Boolean?, imageBase64: String?, trackIds: List<String>?) =
        throw UnsupportedOperationException("KHInsider does not support editing playlists")
    override suspend fun deletePlaylist(id: String) = throw UnsupportedOperationException("KHInsider does not support deleting playlists")
    override suspend fun addTracksToPlaylist(playlistId: String, trackIds: List<String>) = throw UnsupportedOperationException("KHInsider does not support playlists")
    override suspend fun removeTracksFromPlaylist(playlistId: String, trackIds: List<String>) = throw UnsupportedOperationException("KHInsider does not support playlists")
}
