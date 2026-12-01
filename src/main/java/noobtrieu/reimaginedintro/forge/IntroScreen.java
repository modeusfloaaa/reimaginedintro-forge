package noobtrieu.reimaginedintro.forge;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Full-screen intro player. Adapted from Reimagined Intro's IntroScreen / IntroManager /
 * IntroSoundController, trimmed to "play the chosen pack's intro, then open the next screen".
 */
public class IntroScreen extends Screen {
    private static final long FADE_IN_MS = 400L;
    private static final long SKIP_PROMPT_AFTER_MS = 1500L;
    private static final long PREPARE_LOOP_BEFORE_END_MS = 1500L;

    private final Screen next;
    private final IntroPack pack;
    private final FrameStreamer frames;
    private long startMs = -1L;
    private long pausedAtMs = -1L;
    private long pausedTotalMs = 0L;
    private boolean finished = false;

    public IntroScreen(Screen next) {
        this(next, PackManager.active());
    }

    public IntroScreen(Screen next, IntroPack pack) {
        super(Component.literal("Reimagined Intro"));
        this.next = next;
        this.pack = pack;
        this.frames = new FrameStreamer(pack, false, "intro_frame");
    }

    /** Starts once the loading screen is gone, so the picture and sound line up. */
    private void startIfReady() {
        if (startMs != -1L || finished || minecraft == null) {
            return;
        }
        if (minecraft.getOverlay() != null) {
            return; // Mojang / Drippy loading screen still showing
        }
        if (!minecraft.isWindowActive()) {
            return; // tabbed out: wait until the player comes back
        }
        if (!frames.start()) {
            ReimaginedIntroForge.LOGGER.warn("[ReimaginedIntro] Pack '{}' has no playable intro, skipping", pack.name());
            finish(true);
            return;
        }
        minecraft.getMusicManager().stopPlaying();
        IntroAudio.play(pack.audio());
        startMs = Util.getMillis();
    }

    /** Pauses the intro (picture and sound) while the game window is not focused. */
    private void updatePause() {
        if (startMs == -1L || finished || minecraft == null) {
            return;
        }
        boolean active = minecraft.isWindowActive();
        if (!active && pausedAtMs == -1L) {
            pausedAtMs = Util.getMillis();
            IntroAudio.pause();
        } else if (active && pausedAtMs != -1L) {
            pausedTotalMs += Util.getMillis() - pausedAtMs;
            pausedAtMs = -1L;
            IntroAudio.resume();
        }
    }

    private long elapsedMs() {
        long now = pausedAtMs != -1L ? pausedAtMs : Util.getMillis();
        return now - startMs - pausedTotalMs;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0xFF000000);
        startIfReady();
        if (startMs == -1L || finished) {
            return;
        }
        updatePause();

        long elapsed = elapsedMs();

        // Get the loop's first frame decoding in the background before the intro ends.
        if (elapsed >= pack.introDurationMs() - PREPARE_LOOP_BEFORE_END_MS && next instanceof ReimaginedTitleScreen title) {
            title.prepareLoop();
        }

        frames.show(frames.stepAt(Math.min(elapsed, pack.introDurationMs() - 1L)));
        drawCover(g, frames, this.width, this.height);

        if (elapsed >= pack.introDurationMs()) {
            // The last intro frame is already drawn for this frame, so there is no black flash
            // when the menu takes over. The sound keeps playing, like the original.
            finish(false);
            return;
        }

        if (elapsed < FADE_IN_MS) {
            int alpha = (int) ((1.0F - (float) elapsed / FADE_IN_MS) * 255.0F);
            g.fill(0, 0, this.width, this.height, Math.max(0, Math.min(255, alpha)) << 24);
        }

        if (elapsed > SKIP_PROMPT_AFTER_MS) {
            Component prompt = Component.literal(pausedAtMs != -1L ? "Paused" : "ESC to skip");
            g.drawString(this.font, prompt, this.width - this.font.width(prompt) - 16, this.height - 20, 0x66FFFFFF, false);
        }
    }

    /** Scales the video to cover the whole area (crops instead of showing black bars). */
    static void drawCover(GuiGraphics g, FrameStreamer frames, int width, int height) {
        int texW = frames.width();
        int texH = frames.height();
        float screenAspect = (float) width / (float) height;
        float videoAspect = (float) texW / (float) texH;
        int drawW;
        int drawH;
        if (screenAspect > videoAspect) {
            drawW = width;
            drawH = Math.round(width / videoAspect);
        } else {
            drawH = height;
            drawW = Math.round(height * videoAspect);
        }
        int x = (width - drawW) / 2;
        int y = (height - drawH) / 2;
        g.blit(frames.textureId(), x, y, drawW, drawH, 0.0F, 0.0F, texW, texH, texW, texH);
    }

    @Override
    public void tick() {
        // Ticks keep running when the window is unfocused (render may be throttled by Dynamic FPS).
        updatePause();
        // Keep the menu music from starting on top of the intro sound.
        if (startMs != -1L && !finished && minecraft != null) {
            minecraft.getMusicManager().stopPlaying();
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_ENTER) {
            finish(true);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Clicks don't skip: clicking back into the window after tabbing out would end the intro.
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void finish(boolean skipped) {
        if (finished) {
            return;
        }
        finished = true;
        if (skipped) {
            IntroAudio.stop();
        } else {
            IntroAudio.resume(); // in case it ended while paused
        }
        frames.stop();
        if (minecraft != null) {
            minecraft.setScreen(next);
        }
    }

    @Override
    public void removed() {
        // Frees the frames if something else replaces this screen. The sound is left alone.
        frames.stop();
        super.removed();
    }
}
