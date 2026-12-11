package uz.devops.agent.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SilentTtsClientTest {

    private static final FfmpegRunner FFMPEG = new FfmpegRunner("ffmpeg", "ffprobe", Duration.ofSeconds(60));

    @TempDir
    Path tmp;

    @BeforeAll
    static void requireFfmpeg() {
        boolean available;
        try {
            FFMPEG.ffmpeg("-version");
            available = true;
        } catch (FfmpegException e) {
            available = false;
        }
        assumeTrue(available, "ffmpeg o'rnatilmagan");
    }

    @Test
    void durationFollowsWordCount() {
        assertThat(SilentTtsClient.durationSeconds("")).isEqualTo(2.5);
        assertThat(SilentTtsClient.durationSeconds("bir ikki uch")).isEqualTo(2.5);
        assertThat(SilentTtsClient.durationSeconds("so'z ".repeat(20))).isEqualTo(10.0);
    }

    @Test
    void createsSilentMp3OfExpectedLength() {
        Path out = new SilentTtsClient(FFMPEG).synthesize("so'z ".repeat(12), tmp.resolve("sub/voice.mp3"));

        assertThat(Files.exists(out)).isTrue();
        assertThat(FFMPEG.probeDuration(out)).isCloseTo(6.0, within(0.15));
        String codec = FFMPEG.ffprobe("-v", "error", "-select_streams", "a:0", "-show_entries",
                "stream=codec_name,channels", "-of", "csv=p=0", out.toString()).strip();
        assertThat(codec).isEqualTo("mp3,1");
    }

    @Test
    void ffmpegErrorContainsOnlyStderrTail() {
        assertThatThrownBy(() -> FFMPEG.ffmpeg("-i", tmp.resolve("yoq.mp3").toString(), tmp.resolve("x.mp4").toString()))
                .isInstanceOf(FfmpegException.class)
                .hasMessageContaining("exit")
                .hasMessageContaining("yoq.mp3");
    }

    @Test
    void missingBinaryGivesClearError() {
        FfmpegRunner broken = new FfmpegRunner("/yoq/ffmpeg", "/yoq/ffprobe", Duration.ofSeconds(5));
        assertThatThrownBy(() -> broken.ffmpeg("-version")).hasMessageContaining("ishga tushmadi");
    }

    @Test
    void tailKeepsLastLines() {
        String err = "1\n2\n3\n4\n5\n6\n7\n8\n9\n10\n";
        assertThat(FfmpegRunner.tail(err)).isEqualTo("3 | 4 | 5 | 6 | 7 | 8 | 9 | 10");
    }
}
