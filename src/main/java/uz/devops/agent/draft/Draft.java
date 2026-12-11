package uz.devops.agent.draft;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import uz.devops.agent.content.ContentPackage;
import uz.devops.agent.publish.PublishResult;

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
        Map<String, PublishResult> results,
        Instant publishAt,
        Instant createdAt,
        Instant updatedAt) {

    public Draft {
        results = results == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(results));
    }

    public static Draft create(String id, String topic) {
        Instant now = Instant.now();
        return new Draft(id, topic, DraftStatus.GENERATING, null, null, 0, null, null, Map.of(), null, now, now);
    }

    /** /plan uchun: {@code publishAt} kelganda generatsiya qilinadi. */
    public static Draft scheduled(String id, String topic, Instant publishAt) {
        Instant now = Instant.now();
        return new Draft(id, topic, DraftStatus.SCHEDULED, null, null, 0, null, null, Map.of(), publishAt, now, now);
    }

    public Draft withStatus(DraftStatus s) {
        return new Draft(id, topic, s, content, video, videoSeconds, error, reviewMessageId, results, publishAt, createdAt,
                Instant.now());
    }

    public Draft withContent(ContentPackage c) {
        return new Draft(id, topic, status, c, video, videoSeconds, error, reviewMessageId, results, publishAt, createdAt,
                Instant.now());
    }

    public Draft withVideo(Path v, double seconds) {
        return new Draft(id, topic, status, content, v, seconds, error, reviewMessageId, results, publishAt, createdAt,
                Instant.now());
    }

    public Draft withError(String e) {
        return new Draft(id, topic, status, content, video, videoSeconds, e, reviewMessageId, results, publishAt, createdAt,
                Instant.now());
    }

    public Draft withReviewMessageId(Long m) {
        return new Draft(id, topic, status, content, video, videoSeconds, error, m, results, publishAt, createdAt, Instant.now());
    }

    /** Platforma natijasini qo'shadi yoki yangilaydi (tartib saqlanadi). */
    public Draft withResult(PublishResult r) {
        Map<String, PublishResult> merged = new LinkedHashMap<>(results);
        merged.put(r.platform(), r);
        return new Draft(id, topic, status, content, video, videoSeconds, error, reviewMessageId, merged, publishAt, createdAt,
                Instant.now());
    }

    /** Natijalar bo'yicha yakuniy holat: hammasi ✅ → PUBLISHED, qismi → PARTIALLY_PUBLISHED, hech biri → FAILED. */
    public DraftStatus publishOutcome() {
        long ok = results.values().stream().filter(PublishResult::success).count();
        if (!results.isEmpty() && ok == results.size()) {
            return DraftStatus.PUBLISHED;
        }
        return ok > 0 ? DraftStatus.PARTIALLY_PUBLISHED : DraftStatus.FAILED;
    }
}
