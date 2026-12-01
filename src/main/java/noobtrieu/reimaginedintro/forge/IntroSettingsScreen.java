package noobtrieu.reimaginedintro.forge;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** In-game settings, opened from Mods -> Reimagined Intro -> Config. */
public class IntroSettingsScreen extends Screen {
    private static final int[] VOLUME_STEPS = {0, 25, 50, 75, 100};

    private final Screen parent;
    private Button packButton;
    private Button loopButton;
    private Button startupButton;
    private Button volumeButton;

    public IntroSettingsScreen(Screen parent) {
        super(Component.literal("Reimagined Intro Settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int w = 260;
        int x = (this.width - w) / 2;
        int y = this.height / 6 + 12;
        int step = 24;

        packButton = addRenderableWidget(Button.builder(Component.empty(), b -> cyclePack())
            .bounds(x, y, w, 20).build());
        loopButton = addRenderableWidget(Button.builder(Component.empty(), b -> {
            IntroConfig.get().titleScreenLoop = !IntroConfig.get().titleScreenLoop;
            IntroConfig.get().save();
            refreshLabels();
        }).bounds(x, y + step, w, 20).build());
        startupButton = addRenderableWidget(Button.builder(Component.empty(), b -> {
            IntroConfig.get().playOnStartup = !IntroConfig.get().playOnStartup;
            IntroConfig.get().save();
            refreshLabels();
        }).bounds(x, y + step * 2, w, 20).build());
        volumeButton = addRenderableWidget(Button.builder(Component.empty(), b -> cycleVolume())
            .bounds(x, y + step * 3, w, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Preview intro"), b ->
                minecraft.setScreen(new IntroScreen(this, PackManager.active())))
            .bounds(x, y + step * 4 + 8, w, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Open packs folder"), b ->
                Util.getPlatform().openFile(PackManager.packsFolder().toFile()))
            .bounds(x, y + step * 5 + 8, (w - 4) / 2, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Reload packs"), b -> {
                PackManager.reload();
                refreshLabels();
            })
            .bounds(x + (w + 4) / 2, y + step * 5 + 8, (w - 4) / 2, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
            .bounds(x, this.height - 28, w, 20).build());

        refreshLabels();
    }

    private void cyclePack() {
        List<IntroPack> packs = PackManager.all();
        IntroPack active = PackManager.active();
        int i = packs.indexOf(active);
        IntroPack next = packs.get((i + 1) % packs.size());
        IntroConfig.get().pack = next.id();
        IntroConfig.get().save();
        refreshLabels();
    }

    private void cycleVolume() {
        int current = Math.round(IntroConfig.get().volume * 100.0F);
        int next = VOLUME_STEPS[0];
        for (int v : VOLUME_STEPS) {
            if (v > current) {
                next = v;
                break;
            }
        }
        IntroConfig.get().volume = next / 100.0F;
        IntroConfig.get().save();
        refreshLabels();
    }

    private void refreshLabels() {
        IntroConfig cfg = IntroConfig.get();
        IntroPack pack = PackManager.active();
        packButton.setMessage(Component.literal("Intro: " + pack.name()));
        if (pack.hasLoop()) {
            loopButton.active = true;
            loopButton.setMessage(Component.literal("Title screen loop: " + (cfg.titleScreenLoop ? "ON" : "OFF")));
        } else {
            loopButton.active = false;
            loopButton.setMessage(Component.literal("Title screen loop: not in this pack"));
        }
        startupButton.setMessage(Component.literal("Play intro on startup: " + (cfg.playOnStartup ? "ON" : "OFF")));
        volumeButton.setMessage(Component.literal("Intro volume: " + Math.round(cfg.volume * 100.0F) + "%"));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        g.drawCenteredString(this.font, this.title, this.width / 2, 15, 0xFFFFFF);

        IntroPack pack = PackManager.active();
        String info = pack.introFrameCount() + " intro frames, "
            + (pack.hasLoop() ? pack.loopFrameCount() + " loop frames" : "no loop")
            + ", " + pack.fps() + " fps" + (pack.hasAudio() ? "" : ", no sound");
        g.drawCenteredString(this.font, Component.literal(info).withStyle(ChatFormatting.GRAY), this.width / 2, this.height / 6 - 2, 0xFFFFFF);

        g.drawCenteredString(this.font,
            Component.literal("Add packs: put .zip intro packs in config/reimaginedintro/packs").withStyle(ChatFormatting.DARK_GRAY),
            this.width / 2, this.height - 44, 0xFFFFFF);

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
