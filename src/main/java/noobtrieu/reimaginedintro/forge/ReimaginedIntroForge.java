package noobtrieu.reimaginedintro.forge;

import com.mojang.logging.LogUtils;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;

/**
 * Personal Forge 1.20.1 port of Reimagined Intro by NoobTrieu (MIT licensed).
 *
 * No mixins: the intro is shown the first time the game opens the title screen, and the
 * title-screen loop swaps the title screen's panorama renderer. That keeps it clear of
 * FancyMenu, Drippy Loading Screen and other mods that patch menus.
 */
@Mod(ReimaginedIntroForge.MOD_ID)
public class ReimaginedIntroForge {
    public static final String MOD_ID = "reimaginedintro";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ReimaginedIntroForge() {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientHooks.registerConfigScreen();
        }
    }

    @Mod.EventBusSubscriber(modid = MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class ClientHooks {
        private static boolean startupHandled = false;

        private ClientHooks() {}

        static void registerConfigScreen() {
            // Adds the "Config" button for this mod in the Mods menu.
            ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new IntroSettingsScreen(parent)));
        }

        /** First time the title screen opens: show the intro in front of it. */
        @SubscribeEvent
        public static void onScreenOpening(ScreenEvent.Opening event) {
            if (startupHandled || !(event.getNewScreen() instanceof TitleScreen title)) {
                return;
            }
            startupHandled = true;
            PackManager.reload();
            IntroPack pack = PackManager.active();
            if (IntroConfig.get().playOnStartup && pack.hasIntro()) {
                LOGGER.info("[ReimaginedIntro] Playing intro '{}' before the title screen", pack.name());
                event.setNewScreen(new IntroScreen(title, pack));
            }
        }

        /** Every time a title screen is set up: add or update the animated loop background. */
        @SubscribeEvent
        public static void onScreenInit(ScreenEvent.Init.Post event) {
            if (event.getScreen() instanceof TitleScreen title) {
                LoopPanorama.install(title);
            }
        }

        /** While the intro sound plays on, keep the menu music from starting over it. */
        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            if (IntroAudio.isActive()) {
                Minecraft.getInstance().getMusicManager().stopPlaying();
            } else {
                IntroAudio.cleanupIfDone();
            }
        }

        /** Title screen closed (world joined, Mods menu opened, ...): free the loop's frames. */
        @SubscribeEvent
        public static void onScreenClosing(ScreenEvent.Closing event) {
            if (event.getScreen() instanceof TitleScreen) {
                LoopPanorama.stopCurrent();
            }
        }
    }
}
