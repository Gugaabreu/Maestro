CREATE TABLE ai_usage_feedback (
    usage_id VARCHAR(64) PRIMARY KEY,
    usefulness_score SMALLINT NOT NULL,
    rated_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_ai_usage_feedback_usage
        FOREIGN KEY (usage_id) REFERENCES ai_usage_logs (usage_id),
    CONSTRAINT ck_ai_usage_feedback_score
        CHECK (usefulness_score BETWEEN 1 AND 5)
);
