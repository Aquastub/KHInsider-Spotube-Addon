import type {
  IAudioSourceEndpoint,
  SpotubeAudioSourceContainerPreset,
  SpotubeAudioSourceMatchObject,
  SpotubeAudioSourceStreamObject,
  SpotubeTrackObject,
} from "@spotube-app/plugin";

const BASE = "https://downloads.khinsider.com";
const USER_AGENT = "Mozilla/5.0 (compatible; KHInsiderSpotube/0.3)";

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
  return decode(value.replace(/<script\b[^>]*>[\s\S]*?<\/script>/gi, " ")
    .replace(/<style\b[^>]*>[\s\S]*?<\/style>/gi, " ")
    .replace(/<[^>]*>/g, " ").replace(/\s+/g, " ").trim());
}

function absolute(href: string): string {
  return new URL(decode(href), BASE).toString();
}

function links(html: string): Array<{ href: string; label: string }> {
  const result: Array<{ href: string; label: string }> = [];
  const re = /<a\b([^>]*?)href\s*=\s*(["'])(.*?)\2([^>]*)>([\s\S]*?)<\/a>/gi;
  for (const match of html.matchAll(re)) {
    const href = decode(match[3].trim());
    if (!href || href.startsWith("#") || /^javascript:/i.test(href)) continue;
    result.push({ href, label: stripTags(match[5]) });
  }
  return result;
}

function extension(url: string): string | null {
  return url.match(/\.(mp3|flac|ogg|m4a)(?:[?#]|$)/i)?.[1]?.toLowerCase() ?? null;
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
    const artistNames = track.artists?.map((artist) => artist.name) ?? [];
    const query = [track.name, ...artistNames].filter(Boolean).join(" ").trim();
    if (!query) return [];

    const response = await fetch(`${BASE}/search?search=${encodeURIComponent(query)}`, {
      headers: { "User-Agent": USER_AGENT },
    });
    if (!response.ok) return [];

    const html = await response.text();
    const found = new Map<string, SpotubeAudioSourceMatchObject>();
    for (const link of links(html)) {
      const url = absolute(link.href);
      if (!/^https:\/\/downloads\.khinsider\.com\/(?:game-soundtracks|album)\//i.test(url)) continue;
      if (found.has(url)) continue;
      const title = link.label || decode(url.split("/").pop() ?? "").replace(/[-_]+/g, " ");
      if (!title) continue;
      found.set(url, {
        typeName: "audio_source_match",
        id: url,
        title,
        artists: artistNames,
        duration: track.durationMs,
        thumbnail: track.album?.images?.[0]?.url ?? null,
        externalUri: url,
      });
    }
    return [...found.values()].slice(0, 20);
  }

  async streams(matched: SpotubeAudioSourceMatchObject): Promise<SpotubeAudioSourceStreamObject[]> {
    const pageUrl = matched.externalUri;
    if (!pageUrl.startsWith(BASE + "/")) return [];

    const response = await fetch(pageUrl, { headers: { "User-Agent": USER_AGENT } });
    if (!response.ok) return [];

    const html = await response.text();
    const found = new Map<string, SpotubeAudioSourceStreamObject>();
    for (const link of links(html)) {
      const url = absolute(link.href);
      const ext = extension(url);
      if (!ext || !url.startsWith("https://")) continue;
      const lossless = ext === "flac";
      found.set(url, {
        typeName: "audio_source_stream",
        url,
        container: ext,
        type: lossless ? "lossless" : "lossy",
        codec: ext === "m4a" ? "aac" : ext,
        bitrate: null,
        bitDepth: null,
        sampleRate: null,
      });
    }
    return [...found.values()];
  }
}
