import type {
  ICoreEndpoint,
  PluginConfiguration,
  PluginUpdateAvailable,
  ScrobbleDetails,
} from "@spotube-app/plugin";

export default class CoreEndpoint implements ICoreEndpoint {
  async checkUpdate(_config: PluginConfiguration): Promise<PluginUpdateAvailable | null> {
    return null;
  }

  support(): string {
    return "KHInsider public soundtrack pages only. This plugin does not bypass login, payment, regional, anti-bot, or other access restrictions.";
  }

  async scrobble(_details: ScrobbleDetails): Promise<void> {
    // This audio-source plugin does not provide a scrobbling service.
  }
}
