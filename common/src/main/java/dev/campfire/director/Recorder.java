package dev.campfire.director;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.File;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Pipes the main framebuffer into ffmpeg at a constant frame rate (duplicates/skips by wall clock). */
public final class Recorder {
    static Process proc;
    static OutputStream out;
    static ArrayBlockingQueue<byte[]> q;
    static Thread writer;
    static ByteBuffer pixels;
    static long start, emitted, dropped;
    static int fps, w, h;
    static volatile boolean on;
    static volatile String lastFile = "";
    static volatile String lastError = "";

    static String ffmpeg() {
        String cfg = Config.get().ffmpeg;
        if (cfg != null && !cfg.isBlank()) return cfg;
        String exe = System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win") ? "ffmpeg.exe" : "ffmpeg";
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) for (String dir : pathEnv.split(File.pathSeparator)) {
            Path p = Path.of(dir, exe);
            if (Files.isExecutable(p)) return p.toString();
        }
        for (String p : new String[]{"/opt/homebrew/bin/ffmpeg", "/usr/local/bin/ffmpeg", "/usr/bin/ffmpeg"})
            if (Files.isExecutable(Path.of(p))) return p;
        return null;
    }

    static String encoder() {
        String cfg = Config.get().encoder;
        if (cfg != null && !cfg.isBlank()) return cfg;
        return System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("mac") ? "h264_videotoolbox" : "libx264";
    }

    /** Must run on the render thread. */
    public static String start(String name, int f) throws Exception {
        if (on || (writer != null && writer.isAlive())) return "ERR already recording or still finishing";
        if (f < 1 || f > 240) return "ERR fps must be 1-240";
        String bin = ffmpeg();
        if (bin == null) return "ERR ffmpeg not found (install: " + Studio.ffmpegHint() + "); install it or set \"ffmpeg\" in config/campfire_director.json";
        Path file = Config.safe("recordings", name.endsWith(".mp4") ? name : name + ".mp4");
        RenderTarget rt = Minecraft.getInstance().getMainRenderTarget();
        w = rt.width; h = rt.height; fps = f;
        String enc = encoder();
        var cmd = new java.util.ArrayList<>(java.util.List.of(bin, "-loglevel", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgba",
                "-s", w + "x" + h, "-r", String.valueOf(f), "-i", "-", "-vf", "vflip", "-c:v", enc));
        if (enc.equals("libx264")) cmd.addAll(java.util.List.of("-preset", "veryfast", "-crf", "18"));
        else cmd.addAll(java.util.List.of("-b:v", "60M"));
        cmd.addAll(java.util.List.of("-pix_fmt", "yuv420p", file.toString()));
        proc = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(new File(file + ".log")).start();
        out = proc.getOutputStream();
        q = new ArrayBlockingQueue<>(90);
        pixels = BufferUtils.createByteBuffer(w * h * 4);
        emitted = 0; dropped = 0; start = System.nanoTime(); on = true; lastFile = file.toString(); lastError = "";
        writer = new Thread(() -> {
            try {
                while (on || !q.isEmpty()) {
                    byte[] b = q.poll(200, TimeUnit.MILLISECONDS);
                    if (b != null) out.write(b);
                }
                out.close();
                proc.waitFor(120, TimeUnit.SECONDS);
            } catch (Exception e) {
                // ffmpeg exited or the pipe broke: stop capturing instead of queueing frames forever
                on = false;
                q.clear();
                lastError = "ffmpeg stopped: " + e.getMessage() + " (see " + lastFile + ".log)";
                System.err.println("[campfire-director] recorder: " + lastError);
                proc.destroy();
            }
        }, "campfire-director-rec");
        writer.setDaemon(true);
        writer.start();
        return "OK " + w + "x" + h + " " + file;
    }

    /** Non-blocking: the writer thread drains the queue and closes ffmpeg in the background. */
    public static String stop() {
        if (!on) return "ERR not recording";
        on = false;
        return "OK frames=" + emitted + " dropped=" + dropped + " file=" + lastFile + " (finishing in background; poll 'rec status')";
    }

    public static String status() {
        if (on) return "OK recording frames=" + emitted + " dropped=" + dropped + " queue=" + q.size();
        if (writer != null && writer.isAlive()) return "OK finishing queue=" + q.size();
        return lastError.isEmpty() ? "OK idle last=" + lastFile : "ERR " + lastError;
    }

    /** Called once per rendered frame on the render thread. */
    public static void frame() {
        if (!on) return;
        long n = (long) ((System.nanoTime() - start) / 1e9 * fps) + 1 - emitted;
        if (n <= 0) return;
        RenderTarget rt = Minecraft.getInstance().getMainRenderTarget();
        if (rt.width != w || rt.height != h) return; // window resized: skip until restored
        pixels.clear();
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, rt.frameBufferId);
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
        GL11.glReadPixels(0, 0, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        byte[] b = new byte[w * h * 4]; // one copy per captured frame; reused for duplicates
        pixels.get(b);
        for (long i = 0; i < n; i++) {
            if (!q.offer(b)) dropped++;
            emitted++;
        }
    }
}
