# KHInsider Spotube Addon

An experimental Spotube audio-source plugin that searches KHInsider game soundtrack pages and resolves publicly accessible audio links.

## Build

Requires Node.js 22 and pnpm 10.20.

```sh
pnpm install
pnpm build
```

The build output is `build/KHInsider.smplug`.

## Scope and limitations

- Searches KHInsider using track title and artist names.
- Looks for publicly linked MP3, FLAC, OGG, and M4A files on matched pages.
- Does not bypass login, payment, regional, anti-bot, or other access restrictions.
- KHInsider markup and Spotube's plugin SDK can change. Verify the Actions build and test playback in Spotube before treating a release as stable.

This project is community-maintained and is not affiliated with KHInsider or Spotube.
