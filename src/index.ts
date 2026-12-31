import AudioSourceEndpoint from "./segments/audio_source.js";
import CoreEndpoint from "./segments/core.js";
import type { IPlugin } from "@spotube-app/plugin";

export default class KHInsiderPlugin implements IPlugin {
  audioSource: AudioSourceEndpoint;
  core: CoreEndpoint;

  constructor() {
    this.audioSource = new AudioSourceEndpoint();
    this.core = new CoreEndpoint();
  }
}
