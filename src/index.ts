import type { IPlugin } from "@spotube-app/plugin";
import AlbumEndpoint from "./segments/album.js";
import AudioSourceEndpoint from "./segments/audio_source.js";
import BrowseEndpoint from "./segments/browse.js";
import SearchEndpoint from "./segments/search.js";
import TrackEndpoint from "./segments/track.js";
import CoreEndpoint from "./segments/core.js";

export default class KHInsiderPlugin implements IPlugin {
  album = new AlbumEndpoint();
  audioSource = new AudioSourceEndpoint();
  browse = new BrowseEndpoint();
  search = new SearchEndpoint();
  track = new TrackEndpoint();
  core = new CoreEndpoint();
}
