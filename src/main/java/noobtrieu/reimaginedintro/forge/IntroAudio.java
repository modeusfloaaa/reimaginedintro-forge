package noobtrieu.reimaginedintro.forge;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.openal.AL10;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.libc.LibCStdlib;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;

/**
 * Plays a pack's audio.ogg. Packs live outside Minecraft's resource system, so instead of a
 * sounds.json entry the .ogg is decoded with stb_vorbis and played on one OpenAL source,
 * using the OpenAL context Minecraft's sound engine already set up.
 */
final class IntroAudio {
    private static int source = 0;
    private static int buffer = 0;

    private IntroAudio() {}

    static void play(byte[] ogg) {
        stop();
        if (ogg == null || ogg.length == 0) {
            return;
        }
        float volume = Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.MASTER) * IntroConfig.get().volume;
        if (volume <= 0.0F) {
            return;
        }
        ByteBuffer encoded = MemoryUtil.memAlloc(ogg.length);
        ShortBuffer pcm = null;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            encoded.put(ogg).flip();
            IntBuffer channels = stack.mallocInt(1);
            IntBuffer rate = stack.mallocInt(1);
            pcm = STBVorbis.stb_vorbis_decode_memory(encoded, channels, rate);
            if (pcm == null) {
                ReimaginedIntroForge.LOGGER.warn("[ReimaginedIntro] Could not decode intro audio");
                return;
            }
            int format = channels.get(0) == 1 ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16;
            buffer = AL10.alGenBuffers();
            AL10.alBufferData(buffer, format, pcm, rate.get(0));
            source = AL10.alGenSources();
            AL10.alSourcei(source, AL10.AL_BUFFER, buffer);
            AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
            AL10.alSource3f(source, AL10.AL_POSITION, 0.0F, 0.0F, 0.0F);
            AL10.alSourcef(source, AL10.AL_GAIN, volume);
            AL10.alSourcePlay(source);
        } catch (Throwable t) {
            // No audio device, or the sound engine is not running: play the intro silently.
            ReimaginedIntroForge.LOGGER.warn("[ReimaginedIntro] Could not play intro audio", t);
            stop();
        } finally {
            if (pcm != null) {
                LibCStdlib.free(pcm);
            }
            MemoryUtil.memFree(encoded);
        }
    }

    /** True while the intro sound is playing or paused. */
    static boolean isActive() {
        try {
            if (source == 0) {
                return false;
            }
            int state = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE);
            return state == AL10.AL_PLAYING || state == AL10.AL_PAUSED;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Frees the OpenAL source once the sound has played to the end. */
    static void cleanupIfDone() {
        if (source != 0 && !isActive()) {
            stop();
        }
    }

    static void pause() {
        try {
            if (source != 0) {
                AL10.alSourcePause(source);
            }
        } catch (Throwable ignored) {
        }
    }

    static void resume() {
        try {
            if (source != 0 && AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) == AL10.AL_PAUSED) {
                AL10.alSourcePlay(source);
            }
        } catch (Throwable ignored) {
        }
    }

    static void stop() {
        try {
            if (source != 0) {
                AL10.alSourceStop(source);
                AL10.alDeleteSources(source);
            }
            if (buffer != 0) {
                AL10.alDeleteBuffers(buffer);
            }
        } catch (Throwable ignored) {
        } finally {
            source = 0;
            buffer = 0;
        }
    }
}
