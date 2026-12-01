package noobtrieu.reimaginedintro.forge;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.realmsclient.RealmsMainScreen;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.LanguageSelectScreen;
import net.minecraft.client.gui.screens.OptionsScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.client.gui.ModListScreen;

/**
 * The mod's own main menu, shown instead of Minecraft's title screen while the loop is on.
 *
 * This is what the original mod does with its TitleScreen mixin: the pack's loop plays as the
 * whole background (it carries its own Minecraft logo), the vanilla logo, splash text, version
 * text and extra mod widgets are gone, and the normal menu buttons fade in over one second.
 * Because this is a separate screen and not Minecraft's TitleScreen, FancyMenu layouts, Quark
 * buttons and Forge branding are never drawn on it, and no mixins are needed.
 */
public class ReimaginedTitleScreen extends Screen {
    private static final ResourceLocation ACCESSIBILITY_TEXTURE = new ResourceLocation("textures/gui/accessibility.png");
    private static final long WIDGET_FADE_MS = 1200L;

    private final boolean fadeIn;
    private final IntroPack pack;
    private final FrameStreamer frames;
    private long loopStartMs = -1L;
    private long openedMs = -1L;
    private boolean loopFailed = false;

    public ReimaginedTitleScreen(boolean fadeIn) {
        super(Component.translatable("narrator.screen.title"));
        this.fadeIn = fadeIn;
        this.pack = PackManager.active();
        this.frames = new FrameStreamer(pack, true, "loop_frame");
    }

    /** Called by the intro shortly before it ends, so the first loop frame is ready in time. */
    void prepareLoop() {
        frames.prepare();
    }

    /** True when the settings ask for this screen instead of Minecraft's title screen. */
    public static boolean wanted() {
        return IntroConfig.get().titleScreenLoop && PackManager.active().hasLoop();
    }

    @Override
    protected void init() {
        // Settings changed while away (loop turned off, or another pack picked): hand over.
        if (!wanted()) {
            minecraft.setScreen(new TitleScreen());
            return;
        }
        if (!PackManager.active().id().equals(pack.id())) {
            minecraft.setScreen(new ReimaginedTitleScreen(false));
            return;
        }

        // Same layout as Minecraft 1.20.1's title screen (with Forge's Mods button).
        int y = this.height / 4 + 48;
        int x = this.width / 2 - 100;

        addRenderableWidget(Button.builder(Component.translatable("menu.singleplayer"),
                b -> minecraft.setScreen(new SelectWorldScreen(this)))
            .bounds(x, y, 200, 20).build());

        Button multiplayer = addRenderableWidget(Button.builder(Component.translatable("menu.multiplayer"), b -> {
                Screen next = minecraft.options.skipMultiplayerWarning ? new JoinMultiplayerScreen(this) : new SafetyScreen(this);
                minecraft.setScreen(next);
            })
            .bounds(x, y + 24, 200, 20).build());
        multiplayer.active = minecraft.allowsMultiplayer();

        addRenderableWidget(Button.builder(Component.translatable("fml.menu.mods"),
                b -> minecraft.setScreen(new ModListScreen(this)))
            .bounds(x, y + 48, 98, 20).build());

        Button realms = addRenderableWidget(Button.builder(Component.translatable("menu.online"),
                b -> minecraft.setScreen(new RealmsMainScreen(this)))
            .bounds(x + 102, y + 48, 98, 20).build());
        realms.active = minecraft.allowsRealms();

        addRenderableWidget(new FadingImageButton(this.width / 2 - 124, y + 84, 20, 20, 0, 106, 20,
            AbstractWidget.WIDGETS_LOCATION, 256, 256,
            b -> minecraft.setScreen(new LanguageSelectScreen(this, minecraft.options, minecraft.getLanguageManager())),
            Component.translatable("narrator.button.language")));

        addRenderableWidget(Button.builder(Component.translatable("menu.options"),
                b -> minecraft.setScreen(new OptionsScreen(this, minecraft.options)))
            .bounds(x, y + 84, 98, 20).build());

        addRenderableWidget(Button.builder(Component.translatable("menu.quit"), b -> minecraft.stop())
            .bounds(x + 102, y + 84, 98, 20).build());

        addRenderableWidget(new FadingImageButton(this.width / 2 + 104, y + 84, 20, 20, 0, 0, 20,
            ACCESSIBILITY_TEXTURE, 32, 64,
            b -> minecraft.setScreen(new net.minecraft.client.gui.screens.AccessibilityOptionsScreen(this, minecraft.options)),
            Component.translatable("narrator.button.accessibility")));

        if (openedMs == -1L) {
            openedMs = Util.getMillis();
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0xFF000000);

        if (!loopFailed && (loopStartMs == -1L || !frames.isRunning())) {
            // First draw, or coming back from another menu after the frames were freed.
            // The first frame is decoded right here, so there is no black flash.
            if (frames.start()) {
                loopStartMs = Util.getMillis();
            } else {
                loopFailed = true;
            }
        }
        if (!loopFailed) {
            frames.show(frames.stepAt(Util.getMillis() - loopStartMs));
            IntroScreen.drawCover(g, frames, this.width, this.height);
        }

        // Buttons fade in (ease-out) each time the menu opens, like the original,
        // without vanilla's 1 s dead delay. Coming back from a sub-menu doesn't fade again.
        float alpha = 1.0F;
        if (fadeIn) {
            float t = Mth.clamp((float) (Util.getMillis() - openedMs) / WIDGET_FADE_MS, 0.0F, 1.0F);
            alpha = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        }
        for (GuiEventListener child : children()) {
            if (child instanceof AbstractWidget w) {
                w.setAlpha(alpha);
            }
        }
        if (alpha > 0.02F) {
            super.render(g, mouseX, mouseY, partialTick);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Ignore clicks until the buttons are visible enough to see.
        if (fadeIn && Util.getMillis() - openedMs < WIDGET_FADE_MS / 2) {
            return false;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** Vanilla's ImageButton ignores alpha, so the language/accessibility icons would pop in. */
    private static final class FadingImageButton extends ImageButton {
        FadingImageButton(int x, int y, int w, int h, int u, int v, int vHover, ResourceLocation tex,
                          int texW, int texH, OnPress onPress, Component message) {
            super(x, y, w, h, u, v, vHover, tex, texW, texH, onPress, message);
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            RenderSystem.enableBlend();
            g.setColor(1.0F, 1.0F, 1.0F, this.alpha);
            super.renderWidget(g, mouseX, mouseY, partialTick);
            g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        // Free the loop frames while another menu is open; they reload when we come back.
        frames.stop();
        super.removed();
    }
}
