package uz.devops.agent.media;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Kalitlarsiz lokal test uchun ({@code tts.provider=none}): ffmpeg {@code anullsrc} bilan jim mp3 yaratadi.
 * Davomiylik so'z soniga qarab: ~2 so'z/s, kamida 2.5 s.
 */
public class SilentTtsClient implements TtsClient {

    static final double WORDS_PER_SECOND = 2.0;
    static final double MIN_SECONDS = 2.5;

    private final FfmpegRunner ffmpeg;

    public SilentTtsClient(FfmpegRunner ffmpeg) {
        this.ffmpeg = ffmpeg;
    }

    @Override
    public Path synthesize(String text, Path out) {
        createParent(out);
        ffmpeg.ffmpeg("-y", "-f", "lavfi", "-i", "anullsrc=r=24000:cl=mono",
                "-t", String.format(Locale.ROOT, "%.2f", durationSeconds(text)),
                "-c:a", "libmp3lame", "-b:a", "48k", out.toString());
        return out;
    }

    static double durationSeconds(String text) {
        String t = text == null ? "" : text.strip();
        int words = t.isEmpty() ? 0 : t.split("\\s+").length;
        return Math.max(MIN_SECONDS, words / WORDS_PER_SECOND);
    }

    static void createParent(Path out) {
        try {
            Path parent = out.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
