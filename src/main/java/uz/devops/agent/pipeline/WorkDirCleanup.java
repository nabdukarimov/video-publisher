package uz.devops.agent.pipeline;

import java.time.Duration;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import uz.devops.agent.media.VideoService;

/** 7 kundan eski draft ish papkalarini ishga tushganda va har kuni tozalaydi. */
@Component
public class WorkDirCleanup {

    static final Duration MAX_AGE = Duration.ofDays(7);

    private final VideoService videoService;

    public WorkDirCleanup(VideoService videoService) {
        this.videoService = videoService;
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 24 * 60 * 60 * 1000)
    public void cleanup() {
        videoService.cleanup(MAX_AGE);
    }
}
