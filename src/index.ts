import AudioSourceEndpoint from "./segments/audio_source.js";
import SearchEndpoint from "./segments/search.js";
import CoreEndpoint from "./segments/core.js";
import type { IPlugin } from "@spotube-app/plugin";

export default class KHInsiderPlugin implements IPlugin {
  audioSource = new AudioSourceEndpoint();
  search = new SearchEndpoint();
  core = new CoreEndpoint();
}
