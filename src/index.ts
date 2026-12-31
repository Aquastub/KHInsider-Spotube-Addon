import AudioSourceEndpoint from "./segments/audio_source.js";
import CoreEndpoint from "./segments/core.js";

export default class KHInsiderPlugin {
  audioSource = new AudioSourceEndpoint();
  core = new CoreEndpoint();
}
