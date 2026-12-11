package uz.devops.agent.draft;

import java.nio.file.Path;
import java.time.Instant;
import uz.devops.agent.content.ContentPackage;

/** O'zgarmas draft; o'zgarishlar {@code with*} metodlari orqali yangi nusxa bilan. */
public record Draft(
        String id,
        String topic,
        DraftStatus status,
        ContentPackage content,
        Path video,
        double videoSeconds,
        String error,
        Long reviewMessageId,
        Instant createdAt,
        Instant updatedAt) {

    public static Draft create(String id, String topic) {
        Instant now = Instant.now();
        return new Draft(id, topic, DraftStatus.GENERATING, null, null, 0, null, null, now, now);
    }

    public Draft withStatus(DraftStatus s) {
        return new Draft(id, topic, s, content, video, videoSeconds, error, reviewMessageId, createdAt, Instant.now());
    }

    public Draft withContent(ContentPackage c) {
        return new Draft(id, topic, status, c, video, videoSeconds, error, reviewMessageId, createdAt, Instant.now());
    }

    public Draft withVideo(Path v, double seconds) {
        return new Draft(id, topic, status, content, v, seconds, error, reviewMessageId, createdAt, Instant.now());
    }

    public Draft withError(String e) {
        return new Draft(id, topic, status, content, video, videoSeconds, e, reviewMessageId, createdAt, Instant.now());
    }

    public Draft withReviewMessageId(Long m) {
        return new Draft(id, topic, status, content, video, videoSeconds, error, m, createdAt, Instant.now());
    }
}
