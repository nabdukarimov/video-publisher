package uz.devops.agent.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uz.devops.agent.content.ContentPackage;
import uz.devops.agent.content.Scene;
import uz.devops.agent.content.SceneType;

class VideoServiceTest {

    private static final FfmpegRunner FFMPEG = MediaTestSupport.FFMPEG;

    @TempDir
    Path tmp;

    @BeforeAll
    static void requireFfmpeg() {
        MediaTestSupport.assumeFfmpeg();
    }

    private VideoService service(Path root) {
        return new VideoService(root, new SlideRenderer(new SlideTheme("Test", "DejaVu Sans", "DejaVu Sans Mono")),
                new SilentTtsClient(FFMPEG), new VideoAssembler(FFMPEG), FFMPEG);
    }

    @Test
    void rendersReelsCompatibleVideo() {
        ContentPackage pkg = new ContentPackage("t", "p", "c", "i", List.of(
                new Scene(SceneType.TITLE, "Sarlavha", List.of("oʻzbekcha"), null, "bir ikki"),
                new Scene(SceneType.CODE, "Kod", List.of(), "$ docker ps", "bir ikki uch toʻrt besh olti yetti")));

        VideoResult r = service(tmp).render(pkg, "draft-1");

        // 2.5 s + 3.5 s ovoz, har biriga +0.6 s pauza
        assertThat(r.durationSeconds()).isCloseTo(7.2, within(0.2));
        assertThat(r.video()).isEqualTo(tmp.resolve("draft-1/final.mp4"));
        assertThat(r.workDir().resolve("slides/slide_02.png")).exists();
        assertThat(r.workDir().resolve("audio/voice_02.mp3")).exists();

        String v = FFMPEG.ffprobe("-v", "error", "-select_streams", "v:0", "-show_entries",
                "stream=codec_name,pix_fmt,width,height,r_frame_rate", "-of", "csv=p=0", r.video().toString()).strip();
        assertThat(v).isEqualTo("h264,1080,1920,yuv420p,30/1");
        String a = FFMPEG.ffprobe("-v", "error", "-select_streams", "a:0", "-show_entries",
                "stream=codec_name,sample_rate,channels", "-of", "csv=p=0", r.video().toString()).strip();
        assertThat(a).isEqualTo("aac,44100,1");
        assertThat(moovBeforeMdat(r.video())).as("+faststart: moov atom fayl boshida").isTrue();
    }

    @Test
    void rejectsUnsafeDraftId() {
        assertThatThrownBy(() -> service(tmp).workDirFor("../etc")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cleanupRemovesOnlyOldDirs() throws Exception {
        VideoService s = service(tmp);
        Path old = s.workDirFor("old");
        Files.writeString(old.resolve("final.mp4"), "x");
        Files.setLastModifiedTime(old, FileTime.from(Instant.now().minus(Duration.ofDays(8))));
        Path fresh = s.workDirFor("fresh");

        assertThat(s.cleanup(Duration.ofDays(7))).isEqualTo(1);
        assertThat(old).doesNotExist();
        assertThat(fresh).exists();
    }

    /** MP4 top-level atomlarini o'qib, moov mdat'dan oldin turganini tekshiradi. */
    private static boolean moovBeforeMdat(Path mp4) {
        try {
            byte[] b = Files.readAllBytes(mp4);
            long pos = 0;
            while (pos + 8 <= b.length) {
                long size = ((b[(int) pos] & 0xFFL) << 24) | ((b[(int) pos + 1] & 0xFFL) << 16)
                        | ((b[(int) pos + 2] & 0xFFL) << 8) | (b[(int) pos + 3] & 0xFFL);
                String type = new String(b, (int) pos + 4, 4, java.nio.charset.StandardCharsets.US_ASCII);
                if (type.equals("moov")) {
                    return true;
                }
                if (type.equals("mdat")) {
                    return false;
                }
                if (size < 8) {
                    return false;
                }
                pos += size;
            }
            return false;
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
