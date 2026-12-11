package uz.devops.agent.media;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uz.devops.agent.content.ContentPackage;
import uz.devops.agent.content.Scene;

/**
 * Kontent paketidan video yasaydi: slaydlar → ovoz → segmentlar → final.mp4.
 * Har draft uchun alohida papka: {@code <workDir>/<draftId>/}.
 */
public class VideoService {

    private static final Logger log = LoggerFactory.getLogger(VideoService.class);
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    static final double TARGET_MIN_S = 45;
    static final double TARGET_MAX_S = 90;
    /** Instagram Reels chegaralari. */
    static final double REELS_MIN_S = 3;
    static final double REELS_MAX_S = 15 * 60;
    static final long REELS_MAX_BYTES = 300L * 1024 * 1024;

    private final Path workRoot;
    private final SlideRenderer renderer;
    private final TtsClient tts;
    private final VideoAssembler assembler;
    private final FfmpegRunner ffmpeg;

    public VideoService(Path workRoot, SlideRenderer renderer, TtsClient tts, VideoAssembler assembler,
                        FfmpegRunner ffmpeg) {
        this.workRoot = workRoot;
        this.renderer = renderer;
        this.tts = tts;
        this.assembler = assembler;
        this.ffmpeg = ffmpeg;
    }

    public VideoResult render(ContentPackage pkg, String draftId) {
        Path dir = workDirFor(draftId);
        List<Scene> scenes = pkg.scenes();

        List<Path> slides = renderer.renderAll(scenes, dir.resolve("slides"));
        List<Path> voices = new ArrayList<>();
        for (int i = 0; i < scenes.size(); i++) {
            voices.add(tts.synthesize(scenes.get(i).narration(), dir.resolve("audio").resolve(
                    String.format("voice_%02d.mp3", i + 1))));
        }
        Path video = assembler.assemble(slides, voices, dir);

        double duration = ffmpeg.probeDuration(video);
        long size = size(video);
        if (duration < REELS_MIN_S || duration > REELS_MAX_S) {
            throw new IllegalStateException(String.format("Video davomiyligi %.1f s: Reels uchun 3 s – 15 daqiqa kerak",
                    duration));
        }
        if (size > REELS_MAX_BYTES) {
            throw new IllegalStateException("Video hajmi " + size / (1024 * 1024) + " MB: Reels uchun ≤300 MB kerak");
        }
        if (duration < TARGET_MIN_S || duration > TARGET_MAX_S) {
            log.warn("Video {} s: maqsad {}–{} s", Math.round(duration), (int) TARGET_MIN_S, (int) TARGET_MAX_S);
        }
        log.info("Video tayyor: {} ({} s, {} KB)", video, Math.round(duration), size / 1024);
        return new VideoResult(video, duration, size, dir);
    }

    /** Draft uchun ish papkasi (yaratiladi). */
    public Path workDirFor(String draftId) {
        if (draftId == null || !SAFE_ID.matcher(draftId).matches()) {
            throw new IllegalArgumentException("Noto'g'ri draft id: " + draftId);
        }
        Path dir = workRoot.resolve(draftId);
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new UncheckedIOException("Ish papkasi yaratilmadi: " + dir, e);
        }
        return dir;
    }

    /** {@code maxAge}dan eski draft papkalarini o'chiradi; o'chirilganlar sonini qaytaradi. */
    public int cleanup(Duration maxAge) {
        if (!Files.isDirectory(workRoot)) {
            return 0;
        }
        Instant cutoff = Instant.now().minus(maxAge);
        int removed = 0;
        try (Stream<Path> dirs = Files.list(workRoot)) {
            for (Path dir : dirs.filter(Files::isDirectory).toList()) {
                if (Files.getLastModifiedTime(dir).toInstant().isBefore(cutoff)) {
                    deleteRecursively(dir);
                    removed++;
                }
            }
        } catch (IOException e) {
            log.warn("Ish papkalarini tozalashda xato: {}", e.getMessage());
        }
        if (removed > 0) {
            log.info("{} ta eski ish papkasi o'chirildi", removed);
        }
        return removed;
    }

    private static void deleteRecursively(Path dir) throws IOException {
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        }
    }

    private static long size(Path p) {
        try {
            return Files.size(p);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
