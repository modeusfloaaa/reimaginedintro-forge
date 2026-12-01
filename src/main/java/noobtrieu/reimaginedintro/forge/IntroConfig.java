package noobtrieu.reimaginedintro.forge;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Settings saved in config/reimaginedintro/settings.json. Changed from the in-game settings screen. */
public final class IntroConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static IntroConfig instance;

    /** Id of the chosen pack ("default" = built-in). */
    public String pack = IntroPack.Builtin.ID;
    /** Play the intro when the game starts. */
    public boolean playOnStartup = true;
    /** Show the pack's animated loop behind the title screen (if the pack has one). */
    public boolean titleScreenLoop = true;
    /** Intro sound volume, 0.0 to 1.0 (multiplied by your Master volume). */
    public float volume = 1.0F;

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("reimaginedintro").resolve("settings.json");
    }

    public static synchronized IntroConfig get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    private static IntroConfig load() {
        Path f = file();
        if (Files.isRegularFile(f)) {
            try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                IntroConfig c = GSON.fromJson(r, IntroConfig.class);
                if (c != null) {
                    if (c.pack == null) {
                        c.pack = IntroPack.Builtin.ID;
                    }
                    c.volume = Math.max(0.0F, Math.min(1.0F, c.volume));
                    return c;
                }
            } catch (Exception e) {
                ReimaginedIntroForge.LOGGER.warn("[ReimaginedIntro] Could not read {}, using defaults", f, e);
            }
        }
        IntroConfig c = new IntroConfig();
        c.save();
        return c;
    }

    public synchronized void save() {
        Path f = file();
        try {
            Files.createDirectories(f.getParent());
            try (Writer w = Files.newBufferedWriter(f, StandardCharsets.UTF_8)) {
                GSON.toJson(this, w);
            }
        } catch (Exception e) {
            ReimaginedIntroForge.LOGGER.warn("[ReimaginedIntro] Could not save {}", f, e);
        }
    }
}
