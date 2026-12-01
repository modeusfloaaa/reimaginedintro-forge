package noobtrieu.reimaginedintro.forge;

import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** Finds the built-in pack plus every pack in {@code config/reimaginedintro/packs}. */
public final class PackManager {
    private static final List<IntroPack> packs = new ArrayList<>();

    private PackManager() {}

    public static Path packsFolder() {
        return FMLPaths.CONFIGDIR.get().resolve("reimaginedintro").resolve("packs");
    }

    public static synchronized void reload() {
        packs.forEach(IntroPack::close);
        packs.clear();
        packs.add(new IntroPack.Builtin());

        Path dir = packsFolder();
        try {
            Files.createDirectories(dir);
            try (Stream<Path> s = Files.list(dir)) {
                for (Path p : s.sorted().toList()) {
                    try {
                        IntroPack pack = null;
                        if (Files.isDirectory(p)) {
                            pack = new IntroPack.Folder(p);
                        } else if (p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")) {
                            pack = new IntroPack.Zip(p);
                        }
                        if (pack == null) {
                            continue;
                        }
                        if (!pack.hasIntro() && !pack.hasLoop()) {
                            ReimaginedIntroForge.LOGGER.warn("[ReimaginedIntro] {} has no intro/ or loop/ frames, ignoring", p.getFileName());
                            pack.close();
                            continue;
                        }
                        packs.add(pack);
                        ReimaginedIntroForge.LOGGER.info("[ReimaginedIntro] Found pack '{}' ({} intro frames, {} loop frames, {} fps)",
                            pack.name(), pack.introFrameCount(), pack.loopFrameCount(), pack.fps());
                    } catch (Exception e) {
                        ReimaginedIntroForge.LOGGER.warn("[ReimaginedIntro] Could not read pack {}", p.getFileName(), e);
                    }
                }
            }
        } catch (IOException e) {
            ReimaginedIntroForge.LOGGER.warn("[ReimaginedIntro] Could not read packs folder {}", dir, e);
        }
    }

    public static synchronized List<IntroPack> all() {
        if (packs.isEmpty()) {
            reload();
        }
        return Collections.unmodifiableList(new ArrayList<>(packs));
    }

    /** The pack picked in the settings, falling back to the built-in one. */
    public static synchronized IntroPack active() {
        String wanted = IntroConfig.get().pack;
        for (IntroPack p : all()) {
            if (p.id().equals(wanted)) {
                return p;
            }
        }
        return all().get(0);
    }
}
