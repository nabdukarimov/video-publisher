package uz.devops.agent.draft;

public enum DraftStatus {
    /** /plan orqali rejalashtirilgan: publish_at kelganda generatsiya boshlanadi. */
    SCHEDULED,
    GENERATING,
    PENDING_REVIEW,
    PUBLISHING,
    PUBLISHED,
    PARTIALLY_PUBLISHED,
    FAILED,
    CANCELLED
}
