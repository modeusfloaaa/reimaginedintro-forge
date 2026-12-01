package noobtrieu.reimaginedintro.forge;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PanoramaRenderer;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * Plays a pack's loop frames behind the title screen in place of the spinning panorama.
 *
 * The original mod used mixins for this. Here the title screen's own PanoramaRenderer is
 * swapped for this subclass, so whatever the title screen (or FancyMenu) draws on top
 * stays untouched. If a FancyMenu layout replaces the background, the loop simply isn't shown.
 */
final class LoopPanorama extends PanoramaRenderer {
    private static Field panoramaField;
    private static boolean fieldLookupFailed = false;
    private static LoopPanorama current;

    private final String packId;
    private final FrameStreamer frames;
    private long startMs = -1L;
    private boolean failed = false;

    private LoopPanorama(IntroPack pack) {
        super(TitleScreen.CUBE_MAP);
        this.packId = pack.id();
        this.frames = new FrameStreamer(pack, true, "loop_frame");
    }

    /**
     * Called every time a title screen opens (including going back to it from the Mods menu).
     * Adds, keeps, swaps or removes the loop to match the current settings.
     */
    static void install(TitleScreen screen) {
        IntroPack pack = PackManager.active();
        boolean wanted = IntroConfig.get().titleScreenLoop && pack.hasLoop();
        Field field = findPanoramaField();
        if (field == null) {
            return;
        }
        try {
            Object existing = field.get(screen);
            if (existing instanceof LoopPanorama loop) {
                if (wanted && loop.packId.equals(pack.id())) {
                    current = loop; // same loop; it restarts itself on the next render
                    return;
                }
                loop.frames.stop();
                if (current == loop) {
                    current = null;
                }
                if (!wanted) {
                    field.set(screen, new PanoramaRenderer(TitleScreen.CUBE_MAP)); // back to vanilla
                    return;
                }
            } else if (!wanted) {
                return;
            }
            stopCurrent();
            LoopPanorama loop = new LoopPanorama(pack);
            field.set(screen, loop);
            current = loop;
        } catch (Exception e) {
            ReimaginedIntroForge.LOGGER.warn("[ReimaginedIntro] Could not set up the title-screen loop", e);
        }
    }

    /** Frees the loop's frames once the title screen closes. */
    static void stopCurrent() {
        if (current != null) {
            current.frames.stop();
            current = null;
        }
    }

    private static Field findPanoramaField() {
        if (panoramaField != null || fieldLookupFailed) {
            return panoramaField;
        }
        // Look the field up by type, so it works with obfuscated names in a normal game.
        for (Field f : TitleScreen.class.getDeclaredFields()) {
            if (f.getType() == PanoramaRenderer.class && !Modifier.isStatic(f.getModifiers())) {
                try {
                    f.setAccessible(true);
                    panoramaField = f;
                    return f;
                } catch (Exception e) {
                    break;
                }
            }
        }
        fieldLookupFailed = true;
        ReimaginedIntroForge.LOGGER.warn("[ReimaginedIntro] Title screen panorama field not found, loop disabled");
        return null;
    }

    @Override
    public void render(float deltaT, float alpha) {
        if (failed) {
            super.render(deltaT, alpha);
            return;
        }
        if (startMs == -1L || !frames.isRunning()) {
            // First draw, or the title screen was reopened after its frames were freed.
            if (!frames.start()) {
                failed = true;
                super.render(deltaT, alpha);
                return;
            }
            startMs = Util.getMillis();
        }
        frames.show(frames.stepAt(Util.getMillis() - startMs));

        Minecraft mc = Minecraft.getInstance();
        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();

        // Cover-fit the 16:9 loop over the whole screen.
        float screenAspect = (float) width / (float) height;
        float videoAspect = (float) frames.width() / (float) frames.height();
        float drawW;
        float drawH;
        if (screenAspect > videoAspect) {
            drawW = width;
            drawH = width / videoAspect;
        } else {
            drawH = height;
            drawW = height * videoAspect;
        }
        float x0 = (width - drawW) / 2.0F;
        float y0 = (height - drawH) / 2.0F;
        float x1 = x0 + drawW;
        float y1 = y0 + drawH;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, frames.textureId());
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buf.vertex(x0, y1, 0.0D).uv(0.0F, 1.0F).endVertex();
        buf.vertex(x1, y1, 0.0D).uv(1.0F, 1.0F).endVertex();
        buf.vertex(x1, y0, 0.0D).uv(1.0F, 0.0F).endVertex();
        buf.vertex(x0, y0, 0.0D).uv(0.0F, 0.0F).endVertex();
        BufferUploader.drawWithShader(buf.end());
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
    }
}
