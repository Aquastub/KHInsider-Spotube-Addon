import type { ICoreEndpoint, PluginConfiguration, PluginUpdateAvailable } from "@spotube-app/plugin";

export default class CoreEndpoint implements ICoreEndpoint {
  async checkUpdate(_config: PluginConfiguration): Promise<PluginUpdateAvailable | null> {
    return null;
  }
  support(): string {
    return "KHInsider public soundtrack pages only. This plugin does not bypass login, payment, regional, or other access restrictions.";
  }
}
