import type {
  IAudioSourceEndpoint,
  SpotubeAudioSourceContainerPreset,
  SpotubeAudioSourceMatchObject,
  SpotubeAudioSourceStreamObject,
  SpotubeTrackObject,
} from "@spotube-app/plugin";

const BASE = "https://downloads.khinsider.com";

function decode(value: string): string {
  return value.replace(/&amp;/g, "&").replace(/&#39;|&apos;/g, "'")
    .replace(/&quot;/g, '"').replace(/&lt;/g, "<").replace(/&gt;/g, ">");
}
function absolute(href: string): string {
  return new URL(decode(href), BASE).toString();
}
function text(html: string): string {
  return decode(html.replace(/<[^>]*>/g, " ").replace(/\s+/g, " ").trim());
}

export default class AudioSourceEndpoint implements IAudioSourceEndpoint {
  supportedPresets(): SpotubeAudioSourceContainerPreset[] {
    return ["mp3", "flac", "ogg", "m4a"] as SpotubeAudioSourceContainerPreset[];
  }

  async matches(track: SpotubeTrackObject): Promise<SpotubeAudioSourceMatchObject[]> {
    const query = [track.name, track.artists?.map((a: any) => a.name).join(" ")].filter(Boolean).join(" ");
    if (!query.trim()) return [];
    const response = await fetch(BASE + "/search?search=" + encodeURIComponent(query), {
      headers: { "User-Agent": "Mozilla/5.0 (compatible; KHInsiderSpotube/0.2)" }
    });
    if (!response.ok) return [];
    const html = await response.text();
    const found = new Map<string, SpotubeAudioSourceMatchObject>();
    const re = /<a\\b[^>]*href=["']([^"']*(?:game-soundtracks|album)[^"']*)["'][^>]*>([\\s\\S]*?)<\\/a>/gi;
    for (const m of html.matchAll(re)) {
      const url = absolute(m[1]);
      if (found.has(url)) continue;
      const title = text(m[2]);
      if (!title) continue;
      found.set(url, {
        id: url, title, artists: [], duration: track.duration ?? 0,
        thumbnail: track.album?.images?.[0]?.url ?? "",
        externalUri: url,
      } as unknown as SpotubeAudioSourceMatchObject);
    }
    return [...found.values()].slice(0, 20);
  }

  async streams(matched: SpotubeAudioSourceMatchObject): Promise<SpotubeAudioSourceStreamObject[]> {
    const pageUrl = String((matched as any).externalUri ?? (matched as any).id ?? "");
    if (!pageUrl.startsWith(BASE + "/")) return [];
    const response = await fetch(pageUrl, { headers: { "User-Agent": "Mozilla/5.0 (compatible; KHInsiderSpotube/0.2)" } });
    if (!response.ok) return [];
    const html = await response.text();
    const streams: SpotubeAudioSourceStreamObject[] = [];
    const re = /<a\\b[^>]*href=["']([^"']+\\.(?:mp3|flac|ogg|m4a)(?:\\?[^"']*)?)["'][^>]*>/gi;
    for (const m of html.matchAll(re)) {
      const url = absolute(m[1]);
      const ext = (url.match(/\\.(mp3|flac|ogg|m4a)(?:\\?|$)/i)?.[1] ?? "mp3").toLowerCase();
      streams.push({ url, container: ext, type: "audio" } as unknown as SpotubeAudioSourceStreamObject);
    }
    return streams;
  }
}
