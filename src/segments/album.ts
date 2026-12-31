import type {
  IAlbumEndpoint,
  SpotubeFullAlbumObject,
  SpotubePaginationResponseObject,
  SpotubeSimpleArtistObject,
  SpotubeTrackObject,
  SpotubeImageObject,
} from "@spotube-app/plugin";

const BASE = "https://downloads.khinsider.com";
const UA = "Mozilla/5.0 (compatible; KHInsiderSpotube/0.6)";

function clean(s: string): string {
  return s.replace(/<script\b[^>]*>[\s\S]*?<\/script>/gi, " ")
    .replace(/<style\b[^>]*>[\s\S]*?<\/style>/gi, " ")
    .replace(/<[^>]+>/g, " ").replace(/&amp;/g, "&")
    .replace(/&#39;|&apos;/g, "'").replace(/&quot;/g, '"')
    .replace(/&nbsp;/g, " ").replace(/\s+/g, " ").trim();
}

async function get(url: string): Promise<string | null> {
  try {
    const response = await fetch(url, { headers: { "User-Agent": UA } });
    return response.ok ? await response.text() : null;
  } catch { return null; }
}

function links(source: string, base: string): Array<{ url: string; title: string }> {
  const out: Array<{ url: string; title: string }> = [];
  const re = /<a\b[^>]*href\s*=\s*(["'])(.*?)\1[^>]*>([\s\S]*?)<\/a>/gi;
  for (const m of source.matchAll(re)) {
    try {
      const url = new URL(m[2], base).toString();
      if (new URL(url).hostname === "downloads.khinsider.com") out.push({ url, title: clean(m[3]) });
    } catch {}
  }
  return out;
}

function pageTitle(html: string): string {
  return clean(html.match(/<h1\b[^>]*>([\s\S]*?)<\/h1>/i)?.[1] ?? "");
}

function pageImages(html: string): SpotubeImageObject[] {
  const url = html.match(/<meta\b[^>]*property=["']og:image["'][^>]*content=["']([^"']+)/i)?.[1]
    ?? html.match(/<meta\b[^>]*content=["']([^"']+)["'][^>]*property=["']og:image["']/i)?.[1];
  return url ? [{ typeName: "image", url, width: null, height: null }] : [];
}

function paginate<T extends { typeName: string }>(items: T[], offset = 0, limit = 20): SpotubePaginationResponseObject<T> {
  const page = items.slice(offset, offset + limit);
  const nextOffset = offset + page.length < items.length ? offset + page.length : null;
  return { items: page, limit, total: items.length, nextOffset, hasMore: nextOffset !== null };
}

export async function readKhAlbum(id: string): Promise<{ album: SpotubeFullAlbumObject; tracks: SpotubeTrackObject[] } | null> {
  let url: URL;
  try { url = new URL(id); } catch { return null; }
  if (url.protocol !== "https:" || url.hostname !== "downloads.khinsider.com" ||
      !/^\/(?:game-soundtracks|album)\//.test(url.pathname)) return null;
  const html = await get(url.toString());
  if (!html) return null;

  const artists: SpotubeSimpleArtistObject[] = [];
  const album: SpotubeFullAlbumObject = {
    typeName: "album_full", id: url.toString(), name: pageTitle(html) || url.pathname.split("/").pop() || "Unknown soundtrack",
    artists, images: pageImages(html), releaseDate: "", externalUri: url.toString(),
    totalTracks: 0, albumType: "Album", recordLabel: null, genres: null,
  };
  const tracks: SpotubeTrackObject[] = [];
  for (const row of html.matchAll(/<tr\b[^>]*>([\s\S]*?)<\/tr>/gi)) {
    const audio = links(row[1], url.toString()).find((link) => /\.(mp3|flac|ogg|m4a)(?:[?#]|$)/i.test(link.url));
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

export default class AlbumEndpoint implements IAlbumEndpoint {
  async getAlbum(id: string): Promise<SpotubeFullAlbumObject> {
    const result = await readKhAlbum(id);
    if (!result) throw new Error("KHInsider soundtrack not found or unavailable");
    return result.album;
  }

  async tracks(id: string, offset = 0, limit = 50): Promise<SpotubePaginationResponseObject<SpotubeTrackObject>> {
    const result = await readKhAlbum(id);
    if (!result) return paginate([], offset, limit);
    return paginate(result.tracks, offset, limit);
  }

  async releases(offset = 0, limit = 20): Promise<SpotubePaginationResponseObject<SpotubeFullAlbumObject>> {
    const response = await get(`${BASE}/search?search=${encodeURIComponent("game soundtracks")}`);
    if (!response) return paginate([], offset, limit);
    const found = new Map<string, string>();
    for (const link of links(response, BASE)) {
      if (/^https:\/\/downloads\.khinsider\.com\/(?:game-soundtracks|album)\//i.test(link.url)) found.set(link.url, link.title);
    }
    const albums = await Promise.all([...found.keys()].slice(0, 30).map(async (id) => {
      const result = await readKhAlbum(id);
      return result?.album ?? null;
    }));
    return paginate(albums.filter((item): item is SpotubeFullAlbumObject => item !== null), offset, limit);
  }

  async save(_ids: string[]): Promise<void> {}
  async unsave(_ids: string[]): Promise<void> {}
}
