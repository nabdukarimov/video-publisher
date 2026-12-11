package uz.devops.agent.media;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.time.Duration;

final class MediaTestSupport {

    static final FfmpegRunner FFMPEG = new FfmpegRunner("ffmpeg", "ffprobe", Duration.ofMinutes(2));

    private MediaTestSupport() {
    }

    static void assumeFfmpeg() {
        boolean ok;
        try {
            FFMPEG.ffmpeg("-version");
            ok = true;
        } catch (FfmpegException e) {
            ok = false;
        }
        assumeTrue(ok, "ffmpeg o'rnatilmagan");
    }
}
