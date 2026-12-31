import type { ITrackEndpoint, SpotubeTrackObject } from "@spotube-app/plugin";
import { readKhAlbum } from "./album.js";

export default class TrackEndpoint implements ITrackEndpoint {
  async getTrack(id: string): Promise<SpotubeTrackObject> {
    const url = new URL(id);
    if (url.protocol !== "https:" || url.hostname !== "downloads.khinsider.com") {
      throw new Error("Unsupported KHInsider track URL");
    }
    // KHInsider audio links are represented by the matching album track entry.
    const parts = url.pathname.split("/").filter(Boolean);
    const albumIndex = parts.findIndex((part) => part === "game-soundtracks" || part === "album");
    if (albumIndex < 0 || parts.length <= albumIndex + 1) {
      throw new Error("Track does not belong to a recognized KHInsider soundtrack");
    }
    const albumUrl = `https://downloads.khinsider.com/${parts.slice(0, albumIndex + 2).join("/")}`;
    const result = await readKhAlbum(albumUrl);
    const match = result?.tracks.find((item) => item.id === id || item.externalUri === id);
    if (!match) throw new Error("KHInsider track not found");
    return match;
  }

  async save(_ids: string[]): Promise<void> {}
  async unsave(_ids: string[]): Promise<void> {}
  async radio(_id: string): Promise<SpotubeTrackObject[]> { return []; }
}
