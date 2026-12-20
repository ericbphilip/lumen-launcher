# Lumen Launcher

A fast, warm-gold desktop launcher for **Minecraft: Java Edition**, built with **Java 21** and **JavaFX 21**. Lumen keeps your data local, launches the game with tuned G1GC flags, and shows the live game log inside the main window.

![Lumen Launcher home page](docs/screenshots/home.png)

## Features

- **Accounts** — Microsoft login and offline accounts, with skin preview and upload.
- **Profiles** — separate game folders, memory, JVM arguments, resolution, notes, and pre-launch / post-exit commands for each profile.
- **Versions and loaders** — install and manage Vanilla, Fabric, Quilt, Forge and NeoForge versions, with automatic file download and verification.
- **Fast launch** — starts Minecraft with safe G1GC tuning flags. Flags you already set on a profile are kept and never duplicated.
- **In-window game log** — the live game log opens as a page inside the launcher. It has Stop game, Copy, and Logs buttons. No extra window.
- **Crash helper** — reads the crash report, explains the likely cause in plain words, and offers a "Fix it" button when a fix is known.
- **Playtime and stats** — total and weekly playtime, a 14-day chart, weekly goals, streaks, and badges.
- **Home page** — profile card with 7 hand-drawn banner themes, a Minecraft tip that changes each time the launcher starts, and a permanent VSync / FPS note.
- **Music player** — add your own songs and play them in the launcher. MP3, WAV and M4A work out of the box.
- **Look and feel** — warm gold accent, 6 themes (Dark, Light, AMOLED, Glass, Pixel, Contrast), custom accent colour, corner radius, UI scale, background image or slideshow, and a compact layout.
- **Content tools** — worlds backup and restore, screenshot gallery with Copy and Share, saved servers with live ping, mod folder management, and import from other launchers.
- **Behaviour options** — tray icon, close to tray / taskbar, minimize the launcher when the game starts, launcher update check, and Discord rich presence (optional).
- **Private data** — everything is stored in `%APPDATA%\LumenLauncher`, or in a folder you pick with `--data`.

## Screenshots

| Profiles | Versions |
| --- | --- |
| ![Profiles](docs/screenshots/profiles.png) | ![Versions](docs/screenshots/versions.png) |

| Stats | Music |
| --- | --- |
| ![Stats](docs/screenshots/stats.png) | ![Music](docs/screenshots/music.png) |

| Worlds | Settings |
| --- | --- |
| ![Worlds](docs/screenshots/worlds.png) | ![Settings](docs/screenshots/settings.png) |

## Download

Get the newest files from the [Releases](../../releases) page.

| File | For | Notes |
| --- | --- | --- |
| `Lumen-Launcher-1.0.0-windows-x64.zip` | Windows 10 / 11 (64-bit) | Portable. Unzip it and run `Lumen Launcher.exe`. Java is included. |
| `lumen-launcher-all.jar` | Windows with Java 21 or newer | Run with `java -jar lumen-launcher-all.jar`. |

**If Windows shows "Windows protected your PC":** click **More info** → **Run anyway**. You can also right-click the downloaded zip, open **Properties**, tick **Unblock**, and then extract it.

Why: the launcher has no paid code signing certificate, so Windows SmartScreen does not know the app yet. Windows also marks files from the internet, and it checks unsigned new files before they run. The two steps above tell Windows that you trust the file.

You need a legal copy of Minecraft: Java Edition to play. Lumen Launcher is not an official Minecraft product and is not approved by or associated with Mojang or Microsoft.

## Run from source

Requirements: Java 21 (or newer) and Git. The Gradle wrapper downloads the rest.

```bash
git clone https://github.com/ericbphilip/lumen-launcher.git
cd lumen-launcher

# Run the test suite (includes headless UI snapshots)
./gradlew --no-daemon test

# Build the single-file jar
./gradlew --no-daemon fatJar
java -jar build/libs/lumen-launcher-all.jar

# Build the portable Windows app image with a bundled runtime
./gradlew --no-daemon jpackageImage
# Output: build/jpackage/Lumen Launcher/Lumen Launcher.exe
```

On Windows, use `gradlew.bat` if you are in `cmd.exe` or PowerShell.

Optional: an `.exe` installer can be built with `jpackageInstaller`, but it needs [WiX Toolset](https://wixtoolset.org/) installed.

## Tips

- Turn off VSync and limit your FPS to 200+ in Minecraft for the best experience.
- On first start, Lumen opens a small setup wizard. Pick a name, a version, and you are ready to play.
- Press `Ctrl+K` to open the command palette and jump to any page or profile.
- Press `F5` to refresh every page.
- Use `--data <folder>` to keep a separate portable data folder, for example on a USB drive.

## Project layout

```
src/main/java/io/lumen/launcher/
  auth/        Microsoft and offline accounts
  content/     worlds, screenshots, skins, servers, importing
  core/        settings, JSON, paths, logging, tips
  download/    file downloader, assets, version files
  java/        Java discovery and management
  launch/      launch command, launch service, crash analyzer, playtime
  mods/        mod manager and modpacks
  profiles/    profile model and store
  ui/          JavaFX pages, theme manager, music player
  versions/    version service and mod loaders
src/main/resources/
  css/         base stylesheet plus six themes
  i18n/        messages (English, German, French, Spanish, Portuguese)
  icons/       app icon set
src/test/java/   JUnit 5 tests, including UI smoke snapshots
```

## Copyright and license

Copyright (c) 2026 Eric B. Philip. All rights reserved.

Lumen Launcher and its source code are the property of Eric B. Philip. You may not copy, modify, publish, distribute, sell, or reuse any part of this project without prior written permission. See [LICENSE](LICENSE) for the full terms.

Lumen Launcher is not an official Minecraft product. It is not approved by or associated with Mojang or Microsoft.
