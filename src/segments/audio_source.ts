import type {
  IAudioSourceEndpoint,
  SpotubeAudioSourceContainerPreset,
  SpotubeAudioSourceMatchObject,
  SpotubeAudioSourceStreamObject,
  SpotubeTrackObject,
} from "@spotube-app/plugin";

const BASE = "https://downloads.khinsider.com";
const USER_AGENT = "Mozilla/5.0 (compatible; KHInsiderSpotube/0.4)";
const AUDIO_EXTENSIONS = /\.(mp3|flac|ogg|m4a)(?:[?#]|$)/i;

type HtmlLink = { href: string; label: string };

function decode(value: string): string {
  return value
    .replace(/&amp;/g, "&")
    .replace(/&#39;|&apos;/g, "'")
    .replace(/&quot;/g, '"')
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&#(\d+);/g, (_, n: string) => String.fromCodePoint(Number(n)));
}

function stripTags(value: string): string {
  return decode(value
    .replace(/<script\b[^>]*>[\s\S]*?<\/script>/gi, " ")
    .replace(/<style\b[^>]*>[\s\S]*?<\/style>/gi, " ")
    .replace(/<[^>]*>/g, " ")
    .replace(/\s+/g, " ")
    .trim());
}

function absolute(href: string, base = BASE): string {
  return new URL(decode(href), base).toString();
}

function extractLinks(html: string, base = BASE): HtmlLink[] {
  const found: HtmlLink[] = [];
  const re = /<a\b([^>]*?)href\s*=\s*(["'])(.*?)\2([^>]*)>([\s\S]*?)<\/a>/gi;
  for (const m of html.matchAll(re)) {
    const href = decode(m[3].trim());
    if (!href || href.startsWith("#") || /^javascript:/i.test(href)) continue;
    try {
      found.push({ href: absolute(href, base), label: stripTags(m[5]) });
    } catch {
      // Ignore malformed URLs.
    }
  }
  return found;
}

function durationFromRow(row: string): number {
  const time = stripTags(row).match(/\b(\d{1,3}):(\d{2})\b/);
  return time ? (Number(time[1]) * 60 + Number(time[2])) * 1000 : 0;
}

function score(title: string, target: string): number {
  const clean = (s: string) => s.toLowerCase().normalize("NFKD")
    .replace(/[^a-z0-9]+/g, " ").trim();
  const a = clean(title).split(/\s+/).filter(Boolean);
  const b = clean(target).split(/\s+/).filter(Boolean);
  if (!a.length || !b.length) return 0;
  const set = new Set(a);
  return b.filter((word) => set.has(word)).length / b.length;
}

async function getHtml(url: string): Promise<string | null> {
  try {
    const response = await fetch(url, { headers: { "User-Agent": USER_AGENT } });
    if (!response.ok) return null;
    return await response.text();
  } catch {
    return null;
  }
}

export default class AudioSourceEndpoint implements IAudioSourceEndpoint {
  supportedPresets(): SpotubeAudioSourceContainerPreset[] {
    return [
      { type: "lossy", name: "mp3", qualities: [{ bitrate: 128000 }, { bitrate: 192000 }, { bitrate: 320000 }] },
      { type: "lossy", name: "ogg", qualities: [{ bitrate: 160000 }, { bitrate: 256000 }, { bitrate: 320000 }] },
      { type: "lossy", name: "m4a", qualities: [{ bitrate: 128000 }, { bitrate: 256000 }] },
      { type: "lossless", name: "flac", qualities: [{ bitDepth: 16, sampleRate: 44100 }, { bitDepth: 24, sampleRate: 96000 }] },
    ];
  }

  async matches(track: SpotubeTrackObject): Promise<SpotubeAudioSourceMatchObject[]> {
    const artists = track.artists?.map((artist) => artist.name) ?? [];
    const query = [track.name, ...artists].filter(Boolean).join(" ").trim();
    if (!query) return [];

    const searchUrl = `${BASE}/search?search=${encodeURIComponent(query)}`;
    const searchHtml = await getHtml(searchUrl);
    if (!searchHtml) return [];

    const albumUrls = [...new Set(extractLinks(searchHtml)
      .map((link) => link.href)
      .filter((url) => /^https:\/\/downloads\.khinsider\.com\/(?:game-soundtracks|album)\//i.test(url)))].slice(0, 8);

    const matches: SpotubeAudioSourceMatchObject[] = [];
    const pages = await Promise.all(albumUrls.map(async (url) => ({ url, html: await getHtml(url) })));
    for (const page of pages) {
      if (!page.html) continue;
      const rowRe = /<tr\b[^>]*>([\s\S]*?)<\/tr>/gi;
      for (const rowMatch of page.html.matchAll(rowRe)) {
        const row = rowMatch[1];
        const trackLink = extractLinks(row, page.url).find((link) =>
          AUDIO_EXTENSIONS.test(new URL(link.href).pathname) &&
          new URL(link.href).hostname === "downloads.khinsider.com");
        if (!trackLink) continue;

        const title = trackLink.label || decode(new URL(trackLink.href).pathname.split("/").pop() ?? "")
          .replace(/\.(mp3|flac|ogg|m4a)$/i, "").replace(/^\d+[. _-]*/, "").replace(/[+_]+/g, " ");
        if (!title) continue;
        matches.push({
          typeName: "audio_source_match",
          id: trackLink.href,
          title,
          artists,
          duration: durationFromRow(row) || track.durationMs,
          thumbnail: track.album?.images?.[0]?.url ?? null,
          externalUri: trackLink.href,
        });
      }
    }

    const unique = new Map<string, SpotubeAudioSourceMatchObject>();
    for (const match of matches) {
      if (!unique.has(match.externalUri)) unique.set(match.externalUri, match);
    }
    return [...unique.values()]
      .map((match) => ({ match, relevance: score(match.title, track.name) }))
      .sort((a, b) => b.relevance - a.relevance)
      .slice(0, 30)
      .map(({ match }) => match);
  }

  async streams(matched: SpotubeAudioSourceMatchObject): Promise<SpotubeAudioSourceStreamObject[]> {
    const trackUrl = matched.externalUri;
    let parsed: URL;
    try { parsed = new URL(trackUrl); } catch { return []; }
    if (parsed.protocol !== "https:" || !["downloads.khinsider.com", "vgmtreasurechest.com", "lambda.vgmtreasurechest.com"].includes(parsed.hostname)) return [];

    const makeStream = (url: string): SpotubeAudioSourceStreamObject | null => {
      const ext = new URL(url).pathname.match(AUDIO_EXTENSIONS)?.[1]?.toLowerCase();
      if (!ext) return null;
      return {
        typeName: "audio_source_stream",
        url,
        container: ext,
        type: ext === "flac" ? "lossless" : "lossy",
        codec: ext === "m4a" ? "aac" : ext,
        bitrate: null,
        bitDepth: null,
        sampleRate: null,
      };
    };

    // Album parsing can provide a direct media URL. Do not fetch audio bytes as HTML.
    if (AUDIO_EXTENSIONS.test(parsed.pathname)) {
      const direct = makeStream(trackUrl);
      return direct ? [direct] : [];
    }

    const html = await getHtml(trackUrl);
    if (!html) return [];
    const streams = extractLinks(html, trackUrl)
      .map((link) => makeStream(link.href))
      .filter((stream): stream is SpotubeAudioSourceStreamObject => stream !== null);
    return [...new Map(streams.map((stream) => [stream.url, stream])).values()];
  }
}
