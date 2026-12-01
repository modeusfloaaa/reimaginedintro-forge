# Reimagined Intro – Forge 1.20.1 port (personal use)

Plays an animated intro when the game starts and can show an animated loop behind the
title screen. Unofficial port of [Reimagined Intro](https://github.com/lehoangtrieu-dev/reimagined-intro)
by NoobTrieu (MIT license, see `LICENSE`). The intro clips belong to Mojang and the pack authors.
Personal use only.

## Using it
- The intro plays once at startup. **Esc**, **Space** or **Enter** skips it. It pauses while the game window is not focused.
- Settings: **Mods → Reimagined Intro (Forge 1.20.1 port) → Config**
  - **Intro**: click to cycle through your installed packs
  - **Title screen loop**: animated background behind the main menu (only packs that have one)
  - **Play intro on startup**, **Intro volume**
  - **Preview intro**, **Open packs folder**, **Reload packs**
- Settings are saved in `config/reimaginedintro/settings.json`.

## Intro packs
The default intro is built in. More packs go in `config/reimaginedintro/packs/` as a `.zip`
(or an unzipped folder), in the same format as the original mod's packs:

```
intro_pack.json      { "name": "...", "fps": 25 }
intro/frame_0001.jpg ...
loop/frame_0001.jpg  ...   (optional: title-screen loop)
audio.ogg                  (optional: intro sound)
```

Click **Reload packs** in the settings after adding one, or restart.

Ready-made packs (scaled to 1080p) are in the `packs/` folder of this repo:
`Minecraft_Dungeons_II.zip`, `Panorama_Animation.zip` and `A_Minecraft_Movie.zip`
(community pack by OPMats). Copy them into
`config/reimaginedintro/packs/`. They are not part of the jar.
Frames at 1920x1080 play smoothest; 1440p works but uses more CPU.

## Differences from the original
- Forge 1.20.1 instead of Fabric/NeoForge 1.21+.
- No mixins, so it stays out of FancyMenu's and Drippy Loading Screen's way.
  The loop replaces the spinning panorama and hides the vanilla logo and splash text
  (the loop video has its own logo). A FancyMenu title-screen layout draws over it, so
  disable that layout if you want the loop with the plain Minecraft buttons.
- No online pack marketplace: packs are installed by dropping zips in the folder.

## Building
Pushing to GitHub builds it automatically (see `.github/workflows/build.yml`); the jar appears
under the Actions run's artifacts. Locally: install JDK 17 and run `gradlew build`; the jar is
in `build/libs/`.
