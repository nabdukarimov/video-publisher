package uz.devops.agent.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class VideoAssemblerTest {

    @TempDir
    Path tmp;

    @BeforeAll
    static void requireFfmpeg() {
        MediaTestSupport.assumeFfmpeg();
    }

    @Test
    void writesConcatListWithRelativeQuotedPaths() throws Exception {
        VideoAssembler assembler = new VideoAssembler(MediaTestSupport.FFMPEG);
        Path a = tmp.resolve("seg_01.mp4");
        Path b = tmp.resolve("it's.mp4");
        // segmentlar yo'q — concat xato beradi, lekin list.txt yozilgan bo'ladi
        assertThatThrownBy(() -> assembler.concat(List.of(a, b), tmp.resolve("final.mp4")))
                .isInstanceOf(FfmpegException.class);
        assertThat(Files.readString(tmp.resolve("list.txt")))
                .isEqualTo("file 'seg_01.mp4'\nfile 'it'\\''s.mp4'\n");
    }

    @Test
    void mismatchedInputsAreRejected() {
        VideoAssembler assembler = new VideoAssembler(MediaTestSupport.FFMPEG);
        assertThatThrownBy(() -> assembler.assemble(List.of(tmp.resolve("a.png")), List.of(), tmp))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
