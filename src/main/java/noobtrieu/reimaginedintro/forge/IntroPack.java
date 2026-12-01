package noobtrieu.reimaginedintro.forge;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * One intro pack, in the same layout the original mod uses:
 * <pre>
 *   intro_pack.json        (name, fps)
 *   intro/frame_0001.jpg   (intro frames)
 *   loop/frame_0001.jpg    (optional title-screen loop frames)
 *   audio.ogg              (optional intro sound)
 * </pre>
 * Packs come from inside the mod jar (the default one) or from
 * {@code config/reimaginedintro/packs} as a .zip file or a folder.
 */
public abstract class IntroPack implements Closeable {
    private static final Pattern FRAME = Pattern.compile("frame_\\d+\\.(jpg|jpeg|png)", Pattern.CASE_INSENSITIVE);

    protected final String id;
    protected String name;
    protected int fps = 25;

    protected IntroPack(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public String id() { return id; }
    public String name() { return name; }
    public int fps() { return fps; }

    public abstract int introFrameCount();
    public abstract int loopFrameCount();
    /** @param index 0-based */
    public abstract InputStream openIntroFrame(int index) throws IOException;
    /** @param index 0-based */
    public abstract InputStream openLoopFrame(int index) throws IOException;
    /** Raw .ogg bytes, or null when the pack has no sound. */
    public abstract byte[] audio();
    public abstract boolean hasAudio();

    public boolean hasIntro() { return introFrameCount() > 0; }
    public boolean hasLoop() { return loopFrameCount() > 0; }

    public long introDurationMs() {
        return introFrameCount() * 1000L / Math.max(1, fps);
    }

    @Override
    public void close() {}

    protected void readManifest(InputStream in) {
        if (in == null) {
            return;
        }
        try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            if (json.has("name")) {
                name = json.get("name").getAsString();
            }
            if (json.has("fps")) {
                int f = json.get("fps").getAsInt();
                if (f > 0 && f <= 120) {
                    fps = f;
                }
            }
        } catch (Exception e) {
            ReimaginedIntroForge.LOGGER.warn("[ReimaginedIntro] Bad intro_pack.json in pack {}", id, e);
        }
    }

    protected static byte[] readAll(InputStream in) throws IOException {
        try (in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(256 * 1024);
            in.transferTo(out);
            return out.toByteArray();
        }
    }

    protected static boolean isFrameIn(String path, String dir) {
        String p = path.replace('\\', '/');
        if (!p.toLowerCase(Locale.ROOT).startsWith(dir + "/")) {
            return false;
        }
        String file = p.substring(dir.length() + 1);
        return !file.contains("/") && FRAME.matcher(file).matches();
    }

    // ------------------------------------------------------------------ built-in default pack

    /** The original "Mojang Reimagined" intro, shipped inside the jar (scaled to 1080p). */
    public static final class Builtin extends IntroPack {
        public static final String ID = "default";
        private static final String ROOT = "/assets/reimaginedintro/packs/default/";

        public Builtin() {
            super(ID, "Reimagined Intro (default)");
            this.fps = 25;
        }

        @Override public int introFrameCount() { return 161; }
        @Override public int loopFrameCount() { return 238; }

        @Override
        public InputStream openIntroFrame(int index) {
            return Builtin.class.getResourceAsStream(String.format(ROOT + "intro/frame_%04d.jpg", index + 1));
        }

        @Override
        public InputStream openLoopFrame(int index) {
            return Builtin.class.getResourceAsStream(String.format(ROOT + "loop/frame_%04d.jpg", index + 1));
        }

        @Override
        public boolean hasAudio() { return true; }

        @Override
        public byte[] audio() {
            InputStream in = Builtin.class.getResourceAsStream(ROOT + "audio.ogg");
            try {
                return in == null ? null : readAll(in);
            } catch (IOException e) {
                return null;
            }
        }
    }

    // ------------------------------------------------------------------ .zip pack

    public static final class Zip extends IntroPack {
        private final ZipFile zip;
        private final List<ZipEntry> intro = new ArrayList<>();
        private final List<ZipEntry> loop = new ArrayList<>();
        private ZipEntry audio;

        public Zip(Path file) throws IOException {
            super(idFor(file), stripExtension(file.getFileName().toString()).replace('_', ' '));
            this.zip = new ZipFile(file.toFile());
            ZipEntry manifest = null;
            for (ZipEntry e : java.util.Collections.list(zip.entries())) {
                if (e.isDirectory()) {
                    continue;
                }
                // Some packs are zipped on Windows with backslashes in the paths.
                String n = e.getName().replace('\\', '/');
                String lower = n.toLowerCase(Locale.ROOT);
                if (isFrameIn(n, "intro")) {
                    intro.add(e);
                } else if (isFrameIn(n, "loop")) {
                    loop.add(e);
                } else if (lower.equals("audio.ogg")) {
                    audio = e;
                } else if (lower.equals("intro_pack.json")) {
                    manifest = e;
                }
            }
            Comparator<ZipEntry> byName = Comparator.comparing(e -> e.getName().replace('\\', '/'));
            intro.sort(byName);
            loop.sort(byName);
            if (manifest != null) {
                readManifest(zip.getInputStream(manifest));
            }
        }

        @Override public int introFrameCount() { return intro.size(); }
        @Override public int loopFrameCount() { return loop.size(); }

        @Override
        public InputStream openIntroFrame(int index) throws IOException {
            return zip.getInputStream(intro.get(index));
        }

        @Override
        public InputStream openLoopFrame(int index) throws IOException {
            return zip.getInputStream(loop.get(index));
        }

        @Override
        public boolean hasAudio() { return audio != null; }

        @Override
        public byte[] audio() {
            try {
                return audio == null ? null : readAll(zip.getInputStream(audio));
            } catch (IOException e) {
                return null;
            }
        }

        @Override
        public void close() {
            try {
                zip.close();
            } catch (IOException ignored) {
            }
        }
    }

    // ------------------------------------------------------------------ unzipped folder pack

    public static final class Folder extends IntroPack {
        private final Path root;
        private final List<Path> intro;
        private final List<Path> loop;

        public Folder(Path root) throws IOException {
            super(idFor(root), root.getFileName().toString().replace('_', ' '));
            this.root = root;
            this.intro = listFrames(root.resolve("intro"));
            this.loop = listFrames(root.resolve("loop"));
            Path manifest = root.resolve("intro_pack.json");
            if (Files.isRegularFile(manifest)) {
                readManifest(Files.newInputStream(manifest));
            }
        }

        private static List<Path> listFrames(Path dir) throws IOException {
            if (!Files.isDirectory(dir)) {
                return List.of();
            }
            try (Stream<Path> s = Files.list(dir)) {
                return s.filter(p -> FRAME.matcher(p.getFileName().toString()).matches()).sorted().toList();
            }
        }

        @Override public int introFrameCount() { return intro.size(); }
        @Override public int loopFrameCount() { return loop.size(); }

        @Override
        public InputStream openIntroFrame(int index) throws IOException {
            return Files.newInputStream(intro.get(index));
        }

        @Override
        public InputStream openLoopFrame(int index) throws IOException {
            return Files.newInputStream(loop.get(index));
        }

        @Override
        public boolean hasAudio() { return Files.isRegularFile(root.resolve("audio.ogg")); }

        @Override
        public byte[] audio() {
            Path a = root.resolve("audio.ogg");
            try {
                return Files.isRegularFile(a) ? Files.readAllBytes(a) : null;
            } catch (IOException e) {
                return null;
            }
        }
    }

    private static String idFor(Path path) {
        return stripExtension(path.getFileName().toString()).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_");
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
