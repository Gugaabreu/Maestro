CREATE TABLE recurrence_threshold_settings (
    company_id VARCHAR(64) PRIMARY KEY,
    minimum_calls INTEGER NOT NULL,
    solution_creation_cost_usd NUMERIC(19, 4) NOT NULL,
    expected_reduction_percent SMALLINT NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by VARCHAR(64) NOT NULL,
    CONSTRAINT fk_recurrence_threshold_company FOREIGN KEY (company_id) REFERENCES companies (company_id),
    CONSTRAINT fk_recurrence_threshold_actor FOREIGN KEY (company_id, updated_by)
        REFERENCES auth_users (company_id, user_id),
    CONSTRAINT ck_recurrence_threshold_minimum CHECK (minimum_calls BETWEEN 1 AND 100000),
    CONSTRAINT ck_recurrence_threshold_cost CHECK (solution_creation_cost_usd > 0
        AND solution_creation_cost_usd <= 1000000),
    CONSTRAINT ck_recurrence_threshold_reduction CHECK (expected_reduction_percent BETWEEN 1 AND 99)
);
