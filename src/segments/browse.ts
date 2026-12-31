import type {
  IBrowseEndpoint,
  SpotubeBrowseSectionObject,
  SpotubeFullArtistObject,
  SpotubePaginationResponseObject,
  SpotubeSimpleAlbumObject,
  SpotubeSimplePlaylistObject,
} from "@spotube-app/plugin";
import AlbumEndpoint from "./album.js";

function page<T extends { typeName: string }>(items: T[], offset = 0, limit = 20): SpotubePaginationResponseObject<T> {
  const selected = items.slice(offset, offset + limit);
  const nextOffset = offset + selected.length < items.length ? offset + selected.length : null;
  return { items: selected, limit, total: items.length, nextOffset, hasMore: nextOffset !== null };
}

export default class BrowseEndpoint implements IBrowseEndpoint {
  private albums = new AlbumEndpoint();

  async sections(offset = 0, limit = 20): Promise<SpotubePaginationResponseObject<SpotubeBrowseSectionObject>> {
    const releases = await this.albums.releases(0, 20);
    const sections: SpotubeBrowseSectionObject[] = [
      {
        typeName: "browse_section",
        id: "khinsider-releases",
        title: "Popular game soundtracks",
        externalUri: "https://downloads.khinsider.com/",
        browseMore: true,
        items: releases.items,
      },
    ];
    return page(sections, offset, limit);
  }

  async sectionItems(
    id: string,
    offset = 0,
    limit = 20,
  ): Promise<SpotubePaginationResponseObject<SpotubeSimplePlaylistObject | SpotubeSimpleAlbumObject | SpotubeFullArtistObject>> {
    if (id !== "khinsider-releases") return page([], offset, limit);
    const releases = await this.albums.releases(offset, limit);
    return page(releases.items.map((album) => ({
      typeName: "album_simple" as const,
      id: album.id,
      name: album.name,
      externalUri: album.externalUri,
      artists: album.artists,
      images: album.images,
      albumType: album.albumType,
      releaseDate: album.releaseDate,
    })), 0, limit);
  }
}
