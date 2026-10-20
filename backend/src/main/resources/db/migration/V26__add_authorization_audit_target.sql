ALTER TABLE authentication_login_events
    ADD COLUMN target_company_id VARCHAR(64);

CREATE INDEX idx_auth_events_target_company_time
    ON authentication_login_events (target_company_id, occurred_at);
