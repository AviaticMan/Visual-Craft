# Visual Craft

Visual Craft is a Minecraft Forge mod for **Minecraft 1.20.1**. It adds a wall-mounted display block that can form larger connected screens and play online video.

> **Project status:** The current development build is functional, but this is an early project release. Expect bugs and compatibility changes.

## Features

- A wall-mounted display block with connected multi-block screen layouts
- A display interface for entering a video URL and controlling playback
- YouTube playback through WATERMeDIA
- Synchronized playback state for players on the same server/world
- An independent **Visual Craft** video-volume slider in Minecraft's Music & Sounds settings
- Single-player pause-menu behavior for active Visual Craft media
- A display blur/rendering effect

## Requirements

- Minecraft **1.20.1**
- Minecraft Forge **47.4.x** (the development project is configured with Forge 47.4.28)
- Java **17**
- WATERMeDIA **3.0.4** and its matching **WATERMeDIA: Binaries 3.0.4** client dependency

WATERMeDIA and its binaries are separate third-party projects and are not bundled in this repository. Install the required client-side dependencies separately.

## Building from source

1. Install a 64-bit Java 17 JDK.
2. Clone or download this repository.
3. Open a terminal in the repository root.
4. Run the Gradle wrapper:

### Windows

```powershell
.\gradlew.bat build
```

### Linux / macOS

```bash
./gradlew build
```

The built mod JAR is written to `build/libs/`. The first build may take some time because Gradle downloads the Minecraft Forge development dependencies.

To launch the Forge development client, use `runClient`:

```bash
./gradlew runClient
```

On Windows, use `gradlew.bat runClient`.

## Using the display

1. Craft and place the Visual Craft display block.
2. Connect compatible display blocks into a larger rectangular screen.
3. Sneak and right-click a display block to open its controls.
4. Enter a supported video URL and choose Play.

Playback depends on the external video provider, network conditions, and WATERMeDIA/FFmpeg stream support. YouTube availability and startup time can vary.

## YouTube buffering notes

WATERMeDIA 3.0.4 resolves the media source before playback starts. Its public API does not expose a fixed 20–30 second pre-buffer setting. See [WATERMEDIA_YOUTUBE_TUNING.md](WATERMEDIA_YOUTUBE_TUNING.md) for current implementation notes and optional troubleshooting settings. The audio-volume control and single-player pause behavior are described in [VIDEO_AUDIO_BEHAVIOR.md](VIDEO_AUDIO_BEHAVIOR.md).

## Contributing

Bug reports and pull requests are welcome. Please read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request. For bugs, include the Minecraft version, Forge version, mod/dependency versions, reproduction steps, and relevant logs with personal information removed.

## Security and privacy

Visual Craft accepts video URLs that are processed by WATERMeDIA and the relevant online media services. Do not submit private URLs, account tokens, personal information, or unredacted logs in public issues. See [SECURITY.md](SECURITY.md).

## Third-party components

This project is built on Minecraft Forge and uses WATERMeDIA and its binaries at runtime. Their code, names, and trademarks remain subject to their respective terms. Notices retained from the original Forge MDK are stored in [`THIRD_PARTY_NOTICES/`](THIRD_PARTY_NOTICES/).

## Licensing

No open-source licence has yet been selected for Visual Craft itself. Until the project owner adds an explicit licence, all rights to the Visual Craft source code and original assets are reserved. See [LICENSING.md](LICENSING.md). The Forge MDK notices in `THIRD_PARTY_NOTICES/` apply only to the third-party Forge material they describe; they do not grant a licence to Visual Craft.
