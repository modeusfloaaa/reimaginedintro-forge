package noobtrieu.reimaginedintro.forge;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Streams a pack's JPG frames into one GPU texture. Adapted from Reimagined Intro's
 * FrameStreamer and NativeImageDecoder: frames are decoded a few steps ahead on background
 * threads and uploaded one at a time, so only a handful are ever held in memory.
 *
 * Time is measured in "steps" (one step = one frame at the pack's fps). In intro mode a step
 * maps straight to a frame; in loop mode the frames repeat forever.
 */
final class FrameStreamer {
    private static final int PREFETCH_AHEAD = 8;

    private final IntroPack pack;
    private final boolean loop;
    private final int frameCount;
    private final ResourceLocation textureId;

    private final Map<Long, NativeImage> ready = new ConcurrentHashMap<>();
    private final Set<Long> queued = ConcurrentHashMap.newKeySet();
    private ExecutorService decoder;
    private Future<NativeImage> firstFrame;
    private DynamicTexture texture;
    private volatile long shownStep = -1L;
    private volatile boolean running = false;
    private int width = 1920;
    private int height = 1080;

    FrameStreamer(IntroPack pack, boolean loop, String textureName) {
        this.pack = pack;
        this.loop = loop;
        this.frameCount = loop ? pack.loopFrameCount() : pack.introFrameCount();
        this.textureId = new ResourceLocation(ReimaginedIntroForge.MOD_ID, textureName);
    }

    ResourceLocation textureId() { return textureId; }
    int width() { return width; }
    int height() { return height; }
    boolean isRunning() { return running; }

    long stepAt(long elapsedMs) {
        long step = elapsedMs * pack.fps() / 1000L;
        return loop ? step : Math.min(step, frameCount - 1L);
    }

    private int frameForStep(long step) {
        return loop ? (int) (step % frameCount) : (int) Math.min(step, frameCount - 1L);
    }

    private ExecutorService ensureDecoder() {
        if (decoder == null) {
            decoder = Executors.newFixedThreadPool(2, r -> {
                Thread t = new Thread(r, "ReimaginedIntro-FrameDecoder");
                t.setDaemon(true);
                return t;
            });
        }
        return decoder;
    }

    /**
     * Starts decoding the first frame in the background ahead of time, so {@link #start()}
     * can show it instantly instead of freezing the game for a frame.
     */
    void prepare() {
        if (running || firstFrame != null || frameCount <= 0) {
            return;
        }
        firstFrame = ensureDecoder().submit(() -> decode(0L));
    }

    /** Shows the first frame (prepared in advance if possible) and starts the background decoders. */
    boolean start() {
        if (running) {
            return true;
        }
        if (frameCount <= 0) {
            return false;
        }
        NativeImage first = null;
        if (firstFrame != null) {
            try {
                first = firstFrame.get();
            } catch (Exception e) {
                first = null;
            }
            firstFrame = null;
        }
        if (first == null) {
            first = decode(0L);
        }
        if (first == null) {
            return false;
        }
        width = first.getWidth();
        height = first.getHeight();
        texture = new DynamicTexture(first);
        Minecraft.getInstance().getTextureManager().register(textureId, texture);
        uploadSmooth();
        shownStep = 0L;
        running = true;
        ensureDecoder();
        prefetchFrom(1L);
        return true;
    }

    /** Shows {@code target} if decoded, otherwise the newest ready step before it. Render thread only. */
    void show(long target) {
        if (!running || target <= shownStep) {
            return;
        }
        NativeImage img = null;
        long picked = -1L;
        for (long s = target; s > shownStep; s--) {
            img = ready.remove(s);
            if (img != null) {
                picked = s;
                break;
            }
        }
        if (img != null) {
            texture.setPixels(img); // closes the previous frame's pixels
            uploadSmooth();
            shownStep = picked;
            dropStepsBefore(picked);
        }
        prefetchFrom(shownStep + 1L);
    }

    /** Frees every decoded frame and the GPU texture. Safe to call more than once. Render thread only. */
    void stop() {
        running = false;
        if (firstFrame != null) {
            Future<NativeImage> f = firstFrame;
            firstFrame = null;
            if (f.isDone()) {
                try {
                    NativeImage img = f.get();
                    if (img != null) {
                        img.close();
                    }
                } catch (Exception ignored) {
                }
            } else {
                f.cancel(true);
            }
        }
        if (decoder != null) {
            decoder.shutdownNow();
            decoder = null;
        }
        ready.values().forEach(NativeImage::close);
        ready.clear();
        queued.clear();
        if (texture != null) {
            // close() frees the pixels and the GL texture id exactly once.
            texture.close();
            texture = null;
        }
        shownStep = -1L;
    }

    private void uploadSmooth() {
        NativeImage pixels = texture.getPixels();
        if (pixels == null) {
            return;
        }
        texture.bind();
        // blur = true -> linear filtering, so the frame scales smoothly to any window size.
        pixels.upload(0, 0, 0, 0, 0, pixels.getWidth(), pixels.getHeight(), true, false, false, false);
    }

    private void prefetchFrom(long fromStep) {
        ExecutorService exec = decoder;
        if (!running || exec == null) {
            return;
        }
        long last = fromStep + PREFETCH_AHEAD - 1L;
        if (!loop) {
            last = Math.min(last, frameCount - 1L);
        }
        for (long s = fromStep; s <= last; s++) {
            if (ready.containsKey(s) || !queued.add(s)) {
                continue;
            }
            final long step = s;
            try {
                exec.submit(() -> {
                    try {
                        if (!running || step <= shownStep) {
                            return; // fell behind, no longer needed
                        }
                        NativeImage img = decode(step);
                        if (img == null) {
                            return;
                        }
                        if (running && step > shownStep) {
                            ready.put(step, img);
                        } else {
                            img.close();
                        }
                    } finally {
                        queued.remove(step);
                    }
                });
            } catch (java.util.concurrent.RejectedExecutionException e) {
                queued.remove(step);
                return; // stopped while scheduling
            }
        }
    }

    private void dropStepsBefore(long step) {
        ready.entrySet().removeIf(e -> {
            if (e.getKey() < step) {
                e.getValue().close();
                return true;
            }
            return false;
        });
    }

    /** Decodes one frame with LWJGL's stb_image into an RGBA NativeImage. */
    private NativeImage decode(long step) {
        int frame = frameForStep(step);
        byte[] bytes;
        try (InputStream in = loop ? pack.openLoopFrame(frame) : pack.openIntroFrame(frame)) {
            if (in == null) {
                ReimaginedIntroForge.LOGGER.warn("[ReimaginedIntro] Missing frame {} in pack {}", frame, pack.id());
                return null;
            }
            bytes = in.readAllBytes();
        } catch (IOException e) {
            ReimaginedIntroForge.LOGGER.warn("[ReimaginedIntro] Failed to read frame {} in pack {}", frame, pack.id(), e);
            return null;
        }

        ByteBuffer encoded = MemoryUtil.memAlloc(bytes.length);
        ByteBuffer pixels = null;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            encoded.put(bytes).flip();
            IntBuffer w = stack.mallocInt(1);
            IntBuffer h = stack.mallocInt(1);
            IntBuffer comp = stack.mallocInt(1);
            pixels = STBImage.stbi_load_from_memory(encoded, w, h, comp, 4);
            if (pixels == null) {
                ReimaginedIntroForge.LOGGER.warn("[ReimaginedIntro] Could not decode frame {} in pack {}: {}",
                    frame, pack.id(), STBImage.stbi_failure_reason());
                return null;
            }
            int imgW = w.get(0);
            int imgH = h.get(0);
            NativeImage image = new NativeImage(NativeImage.Format.RGBA, imgW, imgH, false);
            // stb gives R,G,B,A bytes. Read as little-endian ints, that is the ABGR layout
            // NativeImage stores, so each pixel copies over unchanged.
            IntBuffer src = pixels.order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
            for (int y = 0; y < imgH; y++) {
                int row = y * imgW;
                for (int x = 0; x < imgW; x++) {
                    image.setPixelRGBA(x, y, src.get(row + x));
                }
            }
            return image;
        } finally {
            if (pixels != null) {
                STBImage.stbi_image_free(pixels);
            }
            MemoryUtil.memFree(encoded);
        }
    }
}
