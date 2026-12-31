package com.aquastub.khinsider.metadata

import org.spotube.plugin_interfaces.plugin_apis.metadata.browse.*

class RealMetadataBrowseAPI : MetadataBrowseAPI {
    override suspend fun featured(): List<MetadataBrowseItem> = emptyList()
    override suspend fun genres(): List<MetadataBrowseGenre> = emptyList()
    override suspend fun list(genreId: String, pagination: org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationStrategy?) =
        org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationResult(emptyList<MetadataBrowseSection>(),0,null)
    override suspend fun sublist(genreId: String, sectionId: String, pagination: org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationStrategy?) =
        org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationResult(emptyList<MetadataBrowseItem>(),0,null)
}
