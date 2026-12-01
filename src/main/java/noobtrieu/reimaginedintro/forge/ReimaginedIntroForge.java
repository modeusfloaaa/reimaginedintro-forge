package noobtrieu.reimaginedintro.forge;

import com.mojang.logging.LogUtils;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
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
 * No mixins: the intro is shown the first time the game opens the title screen, and while
 * the loop is on, Minecraft's title screen is swapped for the mod's own (ReimaginedTitleScreen),
 * so FancyMenu, Quark and other menu mods can't draw over the loop.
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

        /**
         * Whenever Minecraft opens its title screen: the first time, play the intro in front of
         * it; and while the loop is on, show the mod's own title screen instead of Minecraft's.
         */
        @SubscribeEvent
        public static void onScreenOpening(ScreenEvent.Opening event) {
            if (!(event.getNewScreen() instanceof TitleScreen title)) {
                return;
            }
            if (!startupHandled) {
                startupHandled = true;
                PackManager.reload();
                IntroPack pack = PackManager.active();
                Screen after = ReimaginedTitleScreen.wanted() ? new ReimaginedTitleScreen(true) : title;
                if (IntroConfig.get().playOnStartup && pack.hasIntro()) {
                    LOGGER.info("[ReimaginedIntro] Playing intro '{}' before the title screen", pack.name());
                    event.setNewScreen(new IntroScreen(after, pack));
                } else if (after != title) {
                    event.setNewScreen(after);
                }
                return;
            }
            if (ReimaginedTitleScreen.wanted()) {
                event.setNewScreen(new ReimaginedTitleScreen(true)); // e.g. after leaving a world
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
    }
}
