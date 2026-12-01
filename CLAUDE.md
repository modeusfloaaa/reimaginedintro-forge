# Reimagined Intro – Forge 1.20.1 port

Personal-use port of https://github.com/lehoangtrieu-dev/reimagined-intro (MIT) to Forge 1.20.1
(Forge 47.x, official mappings, Java 17). Used in the CurseForge pack "Lunchtime Cozy Create and Cooking".

## Rules
- No mixins. The pack crashed before from mixin conflicts (Kaleidoscope Grilling vs Inventory Expanded).
  Hook in through Forge events and our own screens instead.
- Do not add Claude as co-author on commits.
- The jar is built by GitHub Actions on every push to main (`.github/workflows/build.yml`).
  The jar and build.log are force-pushed to the `build-output` branch; STATUS.txt says success/failure.

## How it works (src/main/java/noobtrieu/reimaginedintro/forge)
- `ReimaginedIntroForge` – mod entry. `ScreenEvent.Opening`: first TitleScreen -> `IntroScreen`;
  any TitleScreen while the loop is on -> `ReimaginedTitleScreen`. Client tick stops menu music
  while intro audio plays. Registers the Mods-menu Config button.
- `IntroScreen` – plays the intro frames + audio, cover-fit, fades in from black, pauses while the
  window is unfocused, Esc/Space/Enter skip (clicks don't). On natural end the audio keeps playing.
- `ReimaginedTitleScreen` – own main menu: loop video background + vanilla 1.20.1 button layout,
  buttons (and icon buttons) fade in with an ease-out over 1.2 s whenever the menu is opened fresh. Hands back to vanilla TitleScreen if the loop is turned off.
- `FrameStreamer` – decodes JPG frames with stb_image on 2 background threads into one DynamicTexture
  (intro mode or looping mode, time measured in steps of 1/fps).
- `IntroAudio` – decodes audio.ogg with stb_vorbis and plays it on one OpenAL source.
- `IntroPack` / `PackManager` – built-in default pack (in the jar, 1080p) plus zips/folders in
  `config/reimaginedintro/packs` (original pack format: intro_pack.json, intro/, loop/, audio.ogg).
- `IntroConfig` – `config/reimaginedintro/settings.json`. `IntroSettingsScreen` – in-game settings.

## Packs
`packs/` holds Minecraft_Dungeons_II.zip, Panorama_Animation.zip (scaled to 1080p) and
A_Minecraft_Movie.zip (community pack, OPMats). Not part of the jar.

## Known things
- The pack's FancyMenu title layout (`config/fancymenu/customization/Lunchtime.txt`) only shows when
  the loop is off, because ReimaginedTitleScreen replaces the TitleScreen.
- Untested combos: Realms button, other mods that expect `instanceof TitleScreen`.
