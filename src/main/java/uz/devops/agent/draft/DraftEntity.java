package uz.devops.agent.draft;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** {@code drafts} jadvali qatori. Kontent va natijalar JSON matn sifatida saqlanadi. */
@Entity
@Table(name = "drafts")
public class DraftEntity {

    @Id
    private String id;

    @Column(nullable = false)
    private String topic;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DraftStatus status;

    @Column(name = "content_json")
    private String contentJson;

    @Column(name = "video_path")
    private String videoPath;

    @Column(name = "video_seconds", nullable = false)
    private double videoSeconds;

    private String error;

    @Column(name = "review_message_id")
    private Long reviewMessageId;

    @Column(name = "results_json")
    private String resultsJson;

    @Column(name = "publish_at")
    private Instant publishAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DraftEntity() {
    }

    DraftEntity(String id) {
        this.id = id;
    }

    String getId() { return id; }
    String getTopic() { return topic; }
    void setTopic(String topic) { this.topic = topic; }
    DraftStatus getStatus() { return status; }
    void setStatus(DraftStatus status) { this.status = status; }
    String getContentJson() { return contentJson; }
    void setContentJson(String contentJson) { this.contentJson = contentJson; }
    String getVideoPath() { return videoPath; }
    void setVideoPath(String videoPath) { this.videoPath = videoPath; }
    double getVideoSeconds() { return videoSeconds; }
    void setVideoSeconds(double videoSeconds) { this.videoSeconds = videoSeconds; }
    String getError() { return error; }
    void setError(String error) { this.error = error; }
    Long getReviewMessageId() { return reviewMessageId; }
    void setReviewMessageId(Long reviewMessageId) { this.reviewMessageId = reviewMessageId; }
    String getResultsJson() { return resultsJson; }
    void setResultsJson(String resultsJson) { this.resultsJson = resultsJson; }
    Instant getPublishAt() { return publishAt; }
    void setPublishAt(Instant publishAt) { this.publishAt = publishAt; }
    Instant getCreatedAt() { return createdAt; }
    void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    Instant getUpdatedAt() { return updatedAt; }
    void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
