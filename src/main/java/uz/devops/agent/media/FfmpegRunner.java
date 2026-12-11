package uz.devops.agent.media;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Tizimdagi ffmpeg/ffprobe'ni {@link ProcessBuilder} orqali ishga tushiradi.
 * Xato bo'lsa, exception'ga stderr'ning faqat oxirgi qatorlari qo'shiladi.
 */
public class FfmpegRunner {

    static final int STDERR_TAIL_LINES = 8;

    private final String ffmpegPath;
    private final String ffprobePath;
    private final Duration timeout;

    public FfmpegRunner(String ffmpegPath, String ffprobePath, Duration timeout) {
        this.ffmpegPath = ffmpegPath;
        this.ffprobePath = ffprobePath;
        this.timeout = timeout;
    }

    /** {@code ffmpeg -hide_banner -nostdin <args>} */
    public void ffmpeg(String... args) {
        ffmpeg(Arrays.asList(args));
    }

    public void ffmpeg(List<String> args) {
        List<String> cmd = new ArrayList<>();
        cmd.add(ffmpegPath);
        cmd.add("-hide_banner");
        cmd.add("-nostdin");
        cmd.addAll(args);
        run(cmd);
    }

    /** Media fayl davomiyligi, soniyalarda. */
    public double probeDuration(Path media) {
        String out = run(List.of(ffprobePath, "-v", "error", "-show_entries", "format=duration",
                "-of", "default=noprint_wrappers=1:nokey=1", media.toString())).strip();
        try {
            return Double.parseDouble(out);
        } catch (NumberFormatException e) {
            throw new FfmpegException("ffprobe davomiylikni qaytarmadi: " + media.getFileName() + " → '" + out + "'");
        }
    }

    /** Ixtiyoriy ffprobe chaqiruvi (masalan stream ma'lumotlari uchun); stdout'ni qaytaradi. */
    public String ffprobe(String... args) {
        List<String> cmd = new ArrayList<>();
        cmd.add(ffprobePath);
        cmd.addAll(Arrays.asList(args));
        return run(cmd);
    }

    /** Buyruqni bajaradi va stdout'ni qaytaradi; exit code != 0 bo'lsa {@link FfmpegException}. */
    String run(List<String> cmd) {
        String tool = Path.of(cmd.get(0)).getFileName().toString();
        Process process;
        try {
            process = new ProcessBuilder(cmd).start();
        } catch (IOException e) {
            throw new FfmpegException(tool + " ishga tushmadi (o'rnatilganmi? yo'l: " + cmd.get(0) + ")", e);
        }
        CompletableFuture<String> stdout = CompletableFuture.supplyAsync(() -> read(process.getInputStream()));
        CompletableFuture<String> stderr = CompletableFuture.supplyAsync(() -> read(process.getErrorStream()));
        try {
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                throw new FfmpegException(tool + " " + timeout.toSeconds() + " s ichida tugamadi");
            }
            int code = process.exitValue();
            if (code != 0) {
                throw new FfmpegException(tool + " xato bilan tugadi (exit " + code + "): " + tail(stderr.join()));
            }
            return stdout.join();
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new FfmpegException(tool + " to'xtatildi", e);
        }
    }

    static String tail(String text) {
        List<String> lines = text.strip().lines().filter(l -> !l.isBlank()).toList();
        return String.join(" | ", lines.subList(Math.max(0, lines.size() - STDERR_TAIL_LINES), lines.size()));
    }

    private static String read(InputStream in) {
        try (in) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
