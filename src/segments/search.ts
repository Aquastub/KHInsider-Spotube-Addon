import type {
  ISearchEndpoint,
  SpotubeFullAlbumObject,
  SpotubeFullArtistObject,
  SpotubeFullPlaylistObject,
  SpotubeImageObject,
  SpotubePaginationResponseObject,
  SpotubeSearchResponseObject,
  SpotubeSimpleArtistObject,
  SpotubeTrackObject,
} from "@spotube-app/plugin";

const BASE = "https://downloads.khinsider.com";
type AlbumLink = { url: string; title: string };

function clean(html: string): string {
  return html.replace(/<script\b[^>]*>[\s\S]*?<\/script>/gi, " ")
    .replace(/<style\b[^>]*>[\s\S]*?<\/style>/gi, " ")
    .replace(/<[^>]+>/g, " ").replace(/&amp;/g, "&")
    .replace(/&#39;|&apos;/g, "'").replace(/&quot;/g, '"')
    .replace(/&nbsp;/g, " ").replace(/\s+/g, " ").trim();
}

function getLinks(source: string, base = BASE): AlbumLink[] {
  const result: AlbumLink[] = [];
  const re = /<a\b[^>]*href\s*=\s*(["'])(.*?)\1[^>]*>([\s\S]*?)<\/a>/gi;
  for (const m of source.matchAll(re)) {
    try {
      const url = new URL(m[2], base).toString();
      if (new URL(url).hostname === "downloads.khinsider.com") result.push({ url, title: clean(m[3]) });
    } catch {}
  }
  return result;
}

async function getHtml(url: string): Promise<string | null> {
  try {
    const response = await fetch(url, { headers: { "User-Agent": "Mozilla/5.0 (compatible; KHInsiderSpotube/0.5)" } });
    return response.ok ? await response.text() : null;
  } catch { return null; }
}

function pageTitle(source: string, fallback: string): string {
  return clean(source.match(/<h1\b[^>]*>([\s\S]*?)<\/h1>/i)?.[1] ?? "") || fallback;
}

function pagination<T extends { typeName: string }>(items: T[], offset = 0, limit = 20): SpotubePaginationResponseObject<T> {
  const page = items.slice(offset, offset + limit);
  const nextOffset = offset + page.length < items.length ? offset + page.length : null;
  return { items: page, limit, total: items.length, nextOffset, hasMore: nextOffset !== null };
}

function images(url: string | null): SpotubeImageObject[] {
  return url ? [{ typeName: "image", url, width: null, height: null }] : [];
}

export default class SearchEndpoint implements ISearchEndpoint {
  chips(): string[] { return ["All", "Albums", "Tracks"]; }

  private async albumLinks(query: string): Promise<AlbumLink[]> {
    const source = await getHtml(`${BASE}/search?search=${encodeURIComponent(query)}`);
    if (!source) return [];
    const unique = new Map<string, AlbumLink>();
    for (const item of getLinks(source)) {
      if (/^https:\/\/downloads\.khinsider\.com\/(?:game-soundtracks|album)\//i.test(item.url)) unique.set(item.url, item);
    }
    return [...unique.values()];
  }

  private async readAlbum(item: AlbumLink): Promise<{ album: SpotubeFullAlbumObject; tracks: SpotubeTrackObject[] } | null> {
    const source = await getHtml(item.url);
    if (!source) return null;
    const title = pageTitle(source, item.title);
    const imageUrl = source.match(/<meta\b[^>]*property=["']og:image["'][^>]*content=["']([^"']+)/i)?.[1] ?? null;
    const artists: SpotubeSimpleArtistObject[] = [];
    const album: SpotubeFullAlbumObject = {
      typeName: "album_full", id: item.url, name: title, artists, images: images(imageUrl),
      releaseDate: "", externalUri: item.url, totalTracks: 0, albumType: "Album",
      recordLabel: null, genres: null,
    };
    const tracks: SpotubeTrackObject[] = [];
    for (const row of source.matchAll(/<tr\b[^>]*>([\s\S]*?)<\/tr>/gi)) {
      const audio = getLinks(row[1], item.url).find((link) => /\.(mp3|flac|ogg|m4a)(?:[?#]|$)/i.test(link.url));
      if (!audio) continue;
      const name = audio.title || decodeURIComponent(audio.url.split("/").pop() ?? "").replace(/\.(mp3|flac|ogg|m4a)$/i, "");
      const time = clean(row[1]).match(/\b(\d{1,3}):(\d{2})\b/);
      tracks.push({
        typeName: "track", id: audio.url, name, externalUri: audio.url, artists, album,
        durationMs: time ? (Number(time[1]) * 60 + Number(time[2])) * 1000 : 0,
        isrc: "", explicit: false,
      });
    }
    album.totalTracks = tracks.length;
    return { album, tracks };
  }

  async albums(query: string, offset = 0, limit = 20): Promise<SpotubePaginationResponseObject<SpotubeFullAlbumObject>> {
    const found = await this.albumLinks(query);
    const pages = await Promise.all(found.map((item) => this.readAlbum(item)));
    return pagination(pages.flatMap((page) => page ? [page.album] : []), offset, limit);
  }

  async tracks(query: string, offset = 0, limit = 20): Promise<SpotubePaginationResponseObject<SpotubeTrackObject>> {
    const found = await this.albumLinks(query);
    const pages = await Promise.all(found.slice(0, 12).map((item) => this.readAlbum(item)));
    return pagination(pages.flatMap((page) => page?.tracks ?? []), offset, limit);
  }

  async all(query: string): Promise<SpotubeSearchResponseObject> {
    const [albums, tracks] = await Promise.all([this.albums(query), this.tracks(query, 0, 30)]);
    return { typeName: "search_response", albums: albums.items, artists: [], playlists: [], tracks: tracks.items };
  }

  async artists(_query: string, offset = 0, limit = 20): Promise<SpotubePaginationResponseObject<SpotubeFullArtistObject>> {
    return pagination([], offset, limit);
  }

  async playlists(_query: string, offset = 0, limit = 20): Promise<SpotubePaginationResponseObject<SpotubeFullPlaylistObject>> {
    return pagination([], offset, limit);
  }
}
