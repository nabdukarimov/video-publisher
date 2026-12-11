package uz.devops.agent.media;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Slayd + ovoz juftliklaridan segmentlar yasaydi va ularni bitta MP4 ga birlashtiradi.
 * Natija Reels talablariga mos: H.264 yuv420p, 30 fps, AAC 44.1 kHz mono, moov atom boshida (+faststart).
 */
public class VideoAssembler {

    /** Har sahna oxirida ovozdan keyin qo'shiladigan pauza, soniyada. */
    static final double TAIL_PAUSE = 0.6;

    private final FfmpegRunner ffmpeg;

    public VideoAssembler(FfmpegRunner ffmpeg) {
        this.ffmpeg = ffmpeg;
    }

    /**
     * @param slides PNG slaydlar (1080x1920)
     * @param voices har slayd uchun audio (mp3), xuddi shu tartibda
     * @param dir    segmentlar va final.mp4 yoziladigan papka
     * @return final.mp4 yo'li
     */
    public Path assemble(List<Path> slides, List<Path> voices, Path dir) {
        if (slides.isEmpty() || slides.size() != voices.size()) {
            throw new IllegalArgumentException("slaydlar (" + slides.size() + ") va audio (" + voices.size()
                    + ") soni teng va noldan katta bo'lishi kerak");
        }
        List<Path> segments = new ArrayList<>();
        for (int i = 0; i < slides.size(); i++) {
            Path seg = dir.resolve(String.format("seg_%02d.mp4", i + 1));
            segment(slides.get(i), voices.get(i), seg);
            segments.add(seg);
        }
        return concat(segments, dir.resolve("final.mp4"));
    }

    void segment(Path slide, Path voice, Path out) {
        double seconds = ffmpeg.probeDuration(voice) + TAIL_PAUSE;
        ffmpeg.ffmpeg("-y",
                "-loop", "1", "-framerate", "30", "-i", slide.toString(),
                "-i", voice.toString(),
                "-af", "apad", "-t", String.format(Locale.ROOT, "%.3f", seconds),
                "-c:v", "libx264", "-preset", "veryfast", "-tune", "stillimage", "-pix_fmt", "yuv420p", "-r", "30",
                "-c:a", "aac", "-ar", "44100", "-ac", "1", "-b:a", "128k",
                out.toString());
    }

    Path concat(List<Path> segments, Path out) {
        Path list = out.resolveSibling("list.txt");
        StringBuilder sb = new StringBuilder();
        for (Path seg : segments) {
            // concat demuxer yo'llarni list.txt joylashgan papkaga nisbatan oladi
            String name = list.toAbsolutePath().getParent().relativize(seg.toAbsolutePath()).toString();
            sb.append("file '").append(name.replace("'", "'\\''")).append("'\n");
        }
        try {
            Files.writeString(list, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("list.txt yozilmadi", e);
        }
        ffmpeg.ffmpeg("-y", "-f", "concat", "-safe", "0", "-i", list.toString(),
                "-c", "copy", "-movflags", "+faststart", out.toString());
        return out;
    }
}
