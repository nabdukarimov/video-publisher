-- Draftlar: rejadagi (SCHEDULED), tayyorlanayotgan, ko'rib chiqilayotgan va chiqarilganlar.
-- Uzun matnlar VARCHAR (uzunliksiz): PostgreSQL'da TEXT bilan bir xil.
CREATE TABLE drafts (
    id                VARCHAR(16)              PRIMARY KEY,
    topic             VARCHAR(500)             NOT NULL,
    status            VARCHAR(32)              NOT NULL,
    content_json      VARCHAR,
    video_path        VARCHAR(1024),
    video_seconds     DOUBLE PRECISION         NOT NULL DEFAULT 0,
    error             VARCHAR,
    review_message_id BIGINT,
    results_json      VARCHAR,
    publish_at        TIMESTAMP WITH TIME ZONE,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_drafts_status_publish_at ON drafts (status, publish_at);
