# KHInsider for Spotube 6

A community-maintained Spotube 6 audio-source plugin that searches publicly accessible KHInsider game soundtrack pages and resolves playable audio links.

## Build

Requirements:
- JDK 21
- Gradle 9.4.1
- Network access to Maven Central and the Spotube plugin repositories

Build a development plugin:

```sh
gradle clean packageDevelopmentPlugin
```

The installable archive is generated at:

```
build/distributions/plugin-development.smplug
```

The build uses Spotube's Kotlin Multiplatform, Zipline, and Spotube Gradle plugin toolchain. GitHub Actions builds and uploads the `.smplug` artifact on pushes and pull requests.

## Features

- Searches KHInsider soundtrack album pages using a Spotube track title and artist.
- Supports MP3, FLAC, OGG, and M4A links when those files are publicly exposed by the source page.
- Provides manual audio-source search through Spotube's audio plugin API.
- Requires no KHInsider account.

## Limitations

- KHInsider page markup and accessible download hosts can change.
- Only HTTPS links from KHInsider and its known soundtrack file hosts are accepted.
- This plugin does not bypass login, payment, regional, anti-bot, or other access restrictions.
- A successful build does not replace testing installation and playback in Spotube 6.

This project is community-maintained and is not affiliated with KHInsider or Spotube.
