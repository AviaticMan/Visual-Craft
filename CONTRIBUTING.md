# Contributing to Visual Craft

Thanks for your interest in contributing.

## Before making changes

- Check existing issues and pull requests to avoid duplicate work.
- Keep changes focused and explain the user-visible behavior they affect.
- Do not commit generated output, IDE metadata, local configuration, logs, crash reports, credentials, or personal data.
- Do not add third-party code, textures, models, audio, or other assets unless their licence permits the intended use and the required attribution is included.

## Development setup

- Minecraft 1.20.1
- Forge 47.4.x
- Java 17
- WATERMeDIA 3.0.4 and matching binaries for client video testing

Import the project as a Gradle project. Run `gradlew.bat build` on Windows or `./gradlew build` on Linux/macOS. Use `runClient` for in-game testing.

## Pull requests

Please include:

1. A clear summary of the change and its motivation.
2. The Minecraft, Forge, and dependency versions used for testing.
3. Reproduction or test steps.
4. Screenshots or short clips for visual changes, where useful.
5. Attribution and licence details for any new third-party material.

Do not include private URLs, account information, access tokens, or unredacted logs.
